package com.teample.service;

import com.teample.entity.*;
import com.teample.repository.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

/** Disposable in-memory DB only; Flyway disabled, no external calls, each test rolls back. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:privacy-policy-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
        "app.privacy.deletion-enabled=false", "app.privacy.sweep-ms=999999999",
        "stt.sweep-interval-ms=999999999", "admin.test-enabled=false", "anthropic.api-key=",
        "app.security.token-encryption-key=isolated-test-encryption-key", "kakao.rest-api-key=",
        "payments.toss.client-key=", "payments.toss.secret-key="
})
@Transactional
class PrivacyLifecycleTest {
    @Autowired PrivacyLifecycleService lifecycle;
    @Autowired AccountPolicyService policy;
    @Autowired ServiceAccountRepository accounts;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMemberRepository members;
    @Autowired MinutesRepository minutes;
    @Autowired EntityManager em;
    @BeforeEach void enableOnlyInMemory() { ReflectionTestUtils.setField(lifecycle, "deletionEnabled", true); }
    @AfterEach void disable() { ReflectionTestUtils.setField(lifecycle, "deletionEnabled", false); ReflectionTestUtils.setField(lifecycle, "resultRetentionDays", -1); }

    @Test void sharedOwnerMustTransferAndSingleOwnerMustConfirm() {
        active("owner"); var project = project(false); member(project, "owner", ProjectMemberRole.OWNER); member(project, "other", ProjectMemberRole.MEMBER);
        assertThatThrownBy(() -> lifecycle.requestDeletion("owner", true)).hasMessageContaining("409");
        members.deleteByProjectIdAndUserId(project.getId(), "other"); em.flush();
        assertThatThrownBy(() -> lifecycle.requestDeletion("owner", false)).hasMessageContaining("400");
        assertThat(accounts.findById("owner").orElseThrow().getStatus()).isEqualTo("ACTIVE");
    }
    @Test void withdrawalKeepsSharedMinutesAndTodosAndDetachesMember() {
        active("leaver"); var project = project(false);
        member(project, "owner", ProjectMemberRole.OWNER); member(project, "leaver", ProjectMemberRole.MEMBER);
        var item = minutes(project, "leaver: private original");
        item.setTodos(List.of(new TodoData("todo-id", "leaver", "shared task", "미정")));
        em.flush();
        lifecycle.requestDeletion("leaver", true); lifecycle.cleanAccount("leaver"); em.flush(); em.clear();
        assertThat(members.existsByProjectIdAndUserId(project.getId(), "leaver")).isFalse();
        var remaining = minutes.findById(item.getId()).orElseThrow();
        assertThat(remaining.getRawText()).contains("private original");
        assertThat(remaining.getTodos().getFirst().getName()).isEqualTo("탈퇴한 사용자");
        assertThat(remaining.getTodos().getFirst().getTask()).isEqualTo("shared task");
        assertThat(accounts.findById("leaver").orElseThrow().getStatus()).isEqualTo("DELETING_AUTH");
    }
    @Test void confirmedSingleProjectIsRemovedAndFileDeletionIsQueued() {
        active("owner"); var project = project(false); member(project, "owner", ProjectMemberRole.OWNER);
        minutes(project, "source");
        var transcription = Transcription.builder().project(project).createdBy("owner").status(TranscriptionStatus.COMPLETED).storagePath("test/missing.mp3").build();
        em.persist(transcription); em.flush();
        lifecycle.requestDeletion("owner", true); lifecycle.cleanAccount("owner"); em.flush();
        assertThat(projects.existsById(project.getId())).isFalse();
        assertThat(lifecycle.files()).hasSize(1);
        lifecycle.completeDeletion("owner");
        assertThat(accounts.findById("owner").orElseThrow().getStatus()).isEqualTo("DELETING_AUTH");
    }
    @Test void endedSourcesAreRemovedButUnsetResultPeriodKeepsSharedResultsAndLiveTrash() {
        var ended = project(true); var item = minutes(ended, "source");
        var liveTrash = project(false); liveTrash.markDeleted(AppClock.now()); var trashMinutes = minutes(liveTrash, "restore me");
        em.flush(); lifecycle.cleanEndedProjects(); em.flush(); em.clear();
        assertThat(minutes.findById(item.getId()).orElseThrow().getRawText()).isEmpty();
        assertThat(projects.findById(ended.getId()).orElseThrow().getSourcesDeletedAt()).isNotNull();
        assertThat(minutes.findById(trashMinutes.getId()).orElseThrow().getRawText()).isEqualTo("restore me");
    }
    @Test void configuredResultExpiryDeletesOnlyEndedProject() {
        ReflectionTestUtils.setField(lifecycle, "resultRetentionDays", 1);
        var ended = project(true); ended.setEndedAt(AppClock.now().minusDays(2)); var live = project(false);
        em.flush(); lifecycle.cleanEndedProjects(); em.flush();
        assertThat(projects.existsById(ended.getId())).isFalse(); assertThat(projects.existsById(live.getId())).isTrue();
    }
    @Test void disabledCleanupNeverDeletesSources() {
        ReflectionTestUtils.setField(lifecycle, "deletionEnabled", false);
        var item = minutes(project(true), "keep until approval"); em.flush(); lifecycle.cleanEndedProjects();
        assertThat(minutes.findById(item.getId()).orElseThrow().getRawText()).isEqualTo("keep until approval");
    }
    @Test void paymentRecordsAreSeparatedAndEncryptedWithoutBillingSecrets() {
        active("payer");
        var record = PaymentRecord.builder().userId("payer").subscriptionId("subscription")
                .orderId("order-test").orderName("premium").amount(4900).status("DONE").paymentKey("payment-test").build();
        em.persist(record); em.flush();
        lifecycle.requestDeletion("payer", true); lifecycle.cleanAccount("payer"); em.flush();
        assertThat(em.createQuery("select count(p) from PaymentRecord p", Long.class).getSingleResult()).isZero();
        var archive = em.find(LegalRetentionRecord.class, record.getId());
        assertThat(archive.getEncryptedPayload()).startsWith("enc:").doesNotContain("payer", "payment-test");
        assertThat(archive.getExpiresAt()).isEqualTo(record.getCreatedAt().plusYears(5));
    }
    @Test void completedWithdrawalHistoryExpiresAfterSixMonths() {
        active("former"); lifecycle.requestDeletion("former", true); lifecycle.cleanAccount("former");
        lifecycle.completeDeletion("former");
        var account = accounts.findById("former").orElseThrow(); account.setDeletedAt(AppClock.now().minusMonths(7));
        em.flush(); lifecycle.cleanEndedProjects(); em.flush();
        assertThat(accounts.existsById("former")).isFalse();
        assertThat(em.createQuery("select count(e) from ConsentEvent e where e.userId = 'former'", Long.class).getSingleResult()).isZero();
    }
    private void active(String id) { policy.accept(id, new AccountPolicyService.Acceptance(AccountPolicyService.VERSION, true, true, true, false)); }
    private Project project(boolean ended) {
        return projects.save(Project.builder().name("test").members(List.of()).endDate(ended ? AppClock.today().minusDays(2) : null)
                .status(ended ? ProjectStatus.ENDED : ProjectStatus.ACTIVE).build());
    }
    private void member(Project project, String user, ProjectMemberRole role) {
        members.save(ProjectMember.builder().project(project).userId(user).displayName(user).role(role).build());
    }
    private Minutes minutes(Project project, String text) {
        return minutes.save(Minutes.builder().project(project).meetingDate(AppClock.today()).rawText(text).title("shared result").build());
    }
}
