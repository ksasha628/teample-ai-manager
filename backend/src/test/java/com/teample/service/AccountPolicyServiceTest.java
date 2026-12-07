package com.teample.service;
import com.teample.entity.*;
import com.teample.repository.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountPolicyServiceTest {
    final ServiceAccountRepository accounts = mock(ServiceAccountRepository.class);
    final ConsentEventRepository events = mock(ConsentEventRepository.class);
    final AccountPolicyService service = new AccountPolicyService(accounts, events);
    @Test void requiresEveryMandatoryItemAndCurrentVersion() {
        for (var input : new AccountPolicyService.Acceptance[] {
                new AccountPolicyService.Acceptance(AccountPolicyService.VERSION, false, true, true, false),
                new AccountPolicyService.Acceptance(AccountPolicyService.VERSION, true, false, true, false),
                new AccountPolicyService.Acceptance(AccountPolicyService.VERSION, true, true, false, true),
                new AccountPolicyService.Acceptance("old", true, true, true, true) }) {
            assertThatThrownBy(() -> service.accept("user", input)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        }
        verifyNoInteractions(accounts, events);
    }
    @Test void acceptsWithoutMarketingAndRecordsEachItemAtServerTime() {
        var result = service.accept("user", new AccountPolicyService.Acceptance(AccountPolicyService.VERSION, true, true, true, false));
        assertThat(result.needsConsent()).isFalse(); assertThat(result.marketing()).isFalse();
        var capture = ArgumentCaptor.forClass(ConsentEvent.class);
        verify(events, times(4)).save(capture.capture());
        assertThat(capture.getAllValues()).allSatisfy(e -> {
            assertThat(e.getUserId()).isEqualTo("user"); assertThat(e.getRecordedAt()).isNotNull();
            assertThat(e.getDocumentVersion()).isEqualTo(AccountPolicyService.VERSION);
        });
        assertThat(capture.getAllValues().get(3).isAgreed()).isFalse();
    }
    @Test void marketingWithdrawalIsRecordedAndSignupRetryCannotReverseIt() {
        var account = new ServiceAccount(); account.setUserId("user"); account.setStatus("ACTIVE");
        account.setAgeConfirmed(true); account.setTermsVersion(AccountPolicyService.VERSION); account.setPrivacyVersion(AccountPolicyService.VERSION);
        account.setMarketing(true); when(accounts.findById("user")).thenReturn(Optional.of(account));
        assertThat(service.marketing("user", false).marketing()).isFalse();
        service.accept("user", new AccountPolicyService.Acceptance(AccountPolicyService.VERSION, true, true, true, true));
        assertThat(account.isMarketing()).isFalse(); verify(events, times(1)).save(any());
    }
    @Test void deletedAccountCannotRejoinUsingOldToken() {
        var account = new ServiceAccount(); account.setStatus("DELETING_AUTH");
        when(accounts.findById("user")).thenReturn(Optional.of(account));
        assertThatThrownBy(() -> service.accept("user", new AccountPolicyService.Acceptance(AccountPolicyService.VERSION, true, true, true, false)))
                .hasMessageContaining("403");
        verifyNoInteractions(events);
    }
}
