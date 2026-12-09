package com.teample.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.teample.entity.*;
import com.teample.repository.*;
import com.teample.security.SecretCipher;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;
import java.util.*;

/** DB stages only. File/Auth deletion is retried by PrivacyWorker after commit. */
@Service @RequiredArgsConstructor
public class PrivacyLifecycleService {
    private final ServiceAccountRepository accounts;
    private final ProjectMemberRepository members;
    private final ProjectRepository projects;
    private final MinutesRepository minutes;
    private final TranscriptionRepository transcriptions;
    private final ProjectService projectService;
    private final SecretCipher cipher;
    private final FileDeletionQueue files;
    @PersistenceContext private EntityManager em;
    @Value("${app.privacy.deletion-enabled:false}") private boolean deletionEnabled;
    @Value("${app.privacy.result-retention-days:-1}") private int resultRetentionDays;

    public record OwnedProject(String id, String name, boolean transferRequired) {}
    @Transactional(readOnly = true)
    public List<OwnedProject> owned(String userId) {
        return members.findByUserIdOrderByJoinedAtAsc(userId).stream()
                .filter(m -> m.getRole() == ProjectMemberRole.OWNER)
                .map(m -> new OwnedProject(m.getProject().getId(), m.getProject().getName(),
                        members.findByProjectIdOrderByJoinedAtAsc(m.getProject().getId()).size() > 1)).toList();
    }

    public boolean enabled() { return deletionEnabled; }

    @Transactional
    public void requestDeletion(String userId, boolean confirmSingleProjects) {
        if (!deletionEnabled) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "회원탈퇴 자동 처리가 아직 활성화되지 않았습니다. 고객지원으로 문의해 주세요.");
        List<OwnedProject> owned = owned(userId);
        if (owned.stream().anyMatch(OwnedProject::transferRequired))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "공동 프로젝트 소유권을 먼저 이전해 주세요. 이전이 어려우면 고객지원에 문의해 주세요.");
        if (!owned.isEmpty() && !confirmSingleProjects)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "단독 프로젝트 영구 삭제 확인이 필요합니다.");
        ServiceAccount account = accounts.findById(userId).orElseGet(() -> {
            ServiceAccount fresh = new ServiceAccount(); fresh.setUserId(userId); return fresh;
        });
        if (account.getStatus().startsWith("DELET")) return;
        account.setStatus("DELETING"); account.setMarketing(false);
        account.setDeletionRequestedAt(AppClock.now()); accounts.saveAndFlush(account);
        // Disable all future scheduled actions in the same transaction as access revocation.
        em.createQuery("update Subscription s set s.status = :status, s.nextBillingAt = null, s.canceledAt = :now where s.userId = :user")
                .setParameter("status", SubscriptionStatus.CANCELED).setParameter("now", AppClock.now()).setParameter("user", userId).executeUpdate();
        em.createQuery("update KakaoLink k set k.deadlineReminders = false where k.userId = :user")
                .setParameter("user", userId).executeUpdate();
    }

    @Transactional
    public void cleanAccount(String userId) {
        ServiceAccount account = em.find(ServiceAccount.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (account == null || !"DELETING".equals(account.getStatus())) return;
        for (ProjectMember member : members.findByUserIdOrderByJoinedAtAsc(userId)) {
            Project project = em.find(Project.class, member.getProject().getId(), LockModeType.PESSIMISTIC_WRITE);
            List<ProjectMember> team = members.findByProjectIdOrderByJoinedAtAsc(project.getId());
            if (team.size() == 1) {
                // Explicitly confirmed at request time; still use existing lifecycle operations.
                queueProjectFiles(project.getId(), userId);
                projectService.delete(project.getId());
                projectService.permanentlyDelete(project.getId());
            } else {
                if (member.getRole() == ProjectMemberRole.OWNER)
                    throw new IllegalStateException("Ownership changed during withdrawal; operator review required.");
                scrubMember(project, member, team);
                members.delete(member);
            }
        }
        archivePayments(userId, account);
        for (String entity : List.of("UserPlan", "NotificationLog", "Subscription", "KakaoLink", "PaymentRecord"))
            em.createQuery("delete from " + entity + " e where e.userId = :user").setParameter("user", userId).executeUpdate();
        // Keep only non-identifying aggregate metering records; never retain per-user/project linkage after withdrawal.
        em.createQuery("update AiUsage u set u.userId=null, u.projectId=null, u.requestKey=null, u.inputFingerprint=null, u.resultId=null where u.userId=:user")
                .setParameter("user", userId).executeUpdate();
        em.createQuery("update StorageReservation s set s.userId='withdrawn' where s.userId=:user").setParameter("user", userId).executeUpdate();
        em.createQuery("update SupportTicket t set t.userId='withdrawn', t.subject='[deleted]', t.message='[deleted]', t.reply=null, t.identityVerifiedAt=null where t.userId=:user")
                .setParameter("user", userId).executeUpdate();
        // Preserve financial amounts/status for reconciliation while removing direct identity and free-form text.
        em.createQuery("update RefundRecord r set r.userId='withdrawn', r.actor='withdrawn', r.reason='[withdrawn]' where r.userId=:user")
                .setParameter("user", userId).executeUpdate();
        em.createQuery("delete from ServiceEvent e where e.userId=:user").setParameter("user", userId).executeUpdate();
        em.createQuery("update ProjectInvitation i set i.active = false, i.createdBy = :removed where i.createdBy = :user")
                .setParameter("removed", "withdrawn").setParameter("user", userId).executeUpdate();
        em.createQuery("update Transcription t set t.createdBy = :removed where t.createdBy = :user")
                .setParameter("removed", "withdrawn").setParameter("user", userId).executeUpdate();
        em.createQuery("update UserPlan p set p.grantedBy = :removed where p.grantedBy = :user")
                .setParameter("removed", "withdrawn").setParameter("user", userId).executeUpdate();
        account.setStatus("DELETING_AUTH");
    }

    private void scrubMember(Project project, ProjectMember member, List<ProjectMember> team) {
        String label = "탈퇴한 사용자";
        String detached = "withdrawn:" + UUID.randomUUID();
        em.createQuery("update TodoMemberProgress p set p.userId = :removed, p.memberName = :label, p.assigned = false where p.project.id = :project and p.userId = :user")
                .setParameter("removed", detached).setParameter("label", label).setParameter("project", project.getId())
                .setParameter("user", member.getUserId()).executeUpdate();
        em.createQuery("update IntegratedTodo t set t.assigneeId = null, t.assigneeName = :label where t.project.id = :project and t.assigneeId = :user")
                .setParameter("label", label).setParameter("project", project.getId()).setParameter("user", member.getUserId()).executeUpdate();
        String name = member.getDisplayName();
        // Name-only legacy fields cannot distinguish namesakes. Never rewrite another member's data.
        if (name != null && team.stream().filter(m -> name.equals(m.getDisplayName())).count() == 1) {
            if (project.getMembers() != null) project.setMembers(project.getMembers().stream().filter(n -> !name.equals(n)).toList());
            em.createQuery("update ProjectTodo t set t.sourceAssignee = :label where t.project.id = :project and t.sourceAssignee = :name")
                    .setParameter("label", label).setParameter("project", project.getId()).setParameter("name", name).executeUpdate();
            em.createQuery("update IntegratedTodo t set t.assigneeId = null, t.assigneeName = :label where t.project.id = :project and t.assigneeName = :name and (t.assigneeId is null or t.assigneeId = :name)")
                    .setParameter("label", label).setParameter("project", project.getId()).setParameter("name", name).executeUpdate();
            for (Minutes item : minutes.findByProjectIdOrderByCreatedAtDesc(project.getId())) {
                if (item.getTodos() != null) item.setTodos(item.getTodos().stream().map(todo ->
                        new TodoData(todo.getId(), name.equals(todo.getName()) ? label : todo.getName(), todo.getTask(), todo.getDeadline())).toList());
            }
        }
    }

    private void archivePayments(String userId, ServiceAccount account) {
        List<PaymentRecord> records = em.createQuery("select p from PaymentRecord p where p.userId = :user", PaymentRecord.class)
                .setParameter("user", userId).getResultList();
        if (!records.isEmpty() && !cipher.isEncryptionEnabled())
            throw new IllegalStateException("Legal retention encryption key required.");
        for (PaymentRecord record : records) {
            if (record.getCreatedAt().plusYears(5).isBefore(AppClock.now())) continue;
            LegalRetentionRecord retained = new LegalRetentionRecord(); retained.setId(record.getId());
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("userId", userId); payload.put("orderId", record.getOrderId());
            payload.put("paymentKey", record.getPaymentKey()); payload.put("amount", record.getAmount());
            payload.put("status", record.getStatus()); payload.put("createdAt", record.getCreatedAt().toString());
            payload.put("termsVersion", account.getTermsVersion()); payload.put("acceptedAt", String.valueOf(account.getAcceptedAt()));
            try { retained.setEncryptedPayload(cipher.encrypt(new ObjectMapper().writeValueAsString(payload))); }
            catch (Exception e) { throw new IllegalStateException("Legal retention failed."); }
            retained.setBasis("전자상거래법 시행령 제6조 계약·결제 기록");
            retained.setExpiresAt(record.getCreatedAt().plusYears(5)); em.merge(retained);
        }
    }

    @Transactional
    public void cleanEndedProjects() {
        if (!deletionEnabled) return;
        for (Project candidate : projects.findAll()) {
            Project project = em.find(Project.class, candidate.getId(), LockModeType.PESSIMISTIC_WRITE);
            if (project.isDeleted() && project.getDeletedAt() != null
                    && !project.getDeletedAt().plusDays(90).isAfter(AppClock.now())) {
                queueProjectFiles(project.getId(), null);
                projectService.permanentlyDelete(project.getId());
                continue;
            }
            boolean ended = project.getEndedAt() != null || project.hasEndDatePassed(AppClock.today());
            if (!ended) continue; // A live project in the trash remains restorable with its sources.
            if (project.getEndedAt() == null) project.setEndedAt(project.getEndDate().plusDays(1).atStartOfDay());
            if (project.getSourcesDeletedAt() == null) {
                queueProjectFiles(project.getId(), null);
                transcriptions.deleteByProjectId(project.getId());
                for (Minutes item : minutes.findByProjectIdOrderByCreatedAtDesc(project.getId())) {
                    item.setRawText(""); item.setEvidence(null); item.setTranscriptionId(null);
                }
                project.setSourcesDeletedAt(AppClock.now());
            }
            if (resultRetentionDays >= 0 && !project.getEndedAt().plusDays(resultRetentionDays).isAfter(AppClock.now())) {
                projectService.delete(project.getId()); projectService.permanentlyDelete(project.getId());
            }
        }
        em.createQuery("delete from LegalRetentionRecord r where r.expiresAt < :now").setParameter("now", AppClock.now()).executeUpdate();
        em.createQuery("delete from NotificationLog n where n.sentAt < :before")
                .setParameter("before", AppClock.now().minusMonths(6)).executeUpdate();
        // Six-month processing history. Active consent evidence is retained while the account is active.
        for (ServiceAccount account : accounts.findByStatus("DELETED")) {
            if (account.getDeletedAt() != null && account.getDeletedAt().isBefore(AppClock.now().minusMonths(6))) {
                em.createQuery("delete from ConsentEvent e where e.userId = :user").setParameter("user", account.getUserId()).executeUpdate();
                accounts.delete(account);
            }
        }
    }

    private void queueProjectFiles(String projectId, String accountId) {
        for (Transcription item : transcriptions.findByProjectIdOrderByCreatedAtDesc(projectId)) {
            if (item.getStoragePath() == null || item.getStoragePath().isBlank()) continue;
            files.enqueue(item.getStoragePath(), accountId);
        }
    }
    @Transactional(readOnly = true)
    public List<PrivacyFileJob> files() {
        return em.createQuery("select j from PrivacyFileJob j where j.nextAttemptAt is null or j.nextAttemptAt <= :now order by j.createdAt", PrivacyFileJob.class)
                .setParameter("now", AppClock.now()).setMaxResults(100).getResultList();
    }
    @Transactional public void fileFailed(String id) {
        PrivacyFileJob job = em.find(PrivacyFileJob.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (job == null) return;
        job.setAttempts(job.getAttempts() + 1);
        job.setLastAttemptAt(AppClock.now());
        job.setLastError("FILE_DELETE_FAILED");
        job.setNextAttemptAt(AppClock.now().plusMinutes(Math.min(1440, 1L << Math.min(job.getAttempts(), 10))));
    }
    @Transactional public void accountFailed(String userId, String stage) {
        ServiceAccount account = em.find(ServiceAccount.class, userId, LockModeType.PESSIMISTIC_WRITE);
        if (account == null) return;
        account.setDeletionAttempts(account.getDeletionAttempts() + 1);
        account.setDeletionLastAttemptAt(AppClock.now());
        account.setDeletionLastError(stage);
    }
    @Transactional public void fileCompleted(String id) { PrivacyFileJob job = em.find(PrivacyFileJob.class, id); if (job != null) {
        em.createQuery("delete from StorageReservation s where s.path=:path").setParameter("path", job.getPath()).executeUpdate();
        em.remove(job);
    } }
    @Transactional public void completeDeletion(String userId) {
        if (em.createQuery("select count(j) from PrivacyFileJob j where j.accountId = :user", Long.class).setParameter("user", userId).getSingleResult() > 0) return;
        ServiceAccount account = accounts.findById(userId).orElseThrow();
        if (!"DELETING_AUTH".equals(account.getStatus())) return;
        account.setStatus("DELETED"); account.setDeletedAt(AppClock.now());
    }
}
