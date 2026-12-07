package com.teample.service;
import com.teample.entity.ServiceAccount;
import com.teample.repository.ServiceAccountRepository;
import com.teample.service.transcription.MediaStorageService;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.mockito.Mockito.*;
class PrivacyWorkerTest {
    @Test void externalAuthFailureNeverMarksWithdrawalComplete() {
        var lifecycle = mock(PrivacyLifecycleService.class);
        var accounts = mock(ServiceAccountRepository.class);
        var auth = mock(SupabaseAccountAdmin.class);
        var worker = new PrivacyWorker(lifecycle, accounts, mock(MediaStorageService.class), auth,
                mock(SubscriptionService.class), mock(KakaoLinkService.class));
        var account = new ServiceAccount(); account.setUserId("id"); account.setStatus("DELETING_AUTH");
        when(lifecycle.enabled()).thenReturn(true);
        when(accounts.findByStatus("DELETING_AUTH")).thenReturn(List.of(account));
        doThrow(new IllegalStateException("temporary")).when(auth).delete("id");
        worker.sweep(); worker.sweep();
        verify(auth, times(2)).delete("id"); verify(lifecycle, never()).completeDeletion(anyString());
    }
}
