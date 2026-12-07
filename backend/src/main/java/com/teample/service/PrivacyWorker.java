package com.teample.service;

import com.teample.repository.ServiceAccountRepository;
import com.teample.service.transcription.MediaStorageService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.nio.file.Files;

@Service @RequiredArgsConstructor
public class PrivacyWorker {
    private static final Logger log = LoggerFactory.getLogger(PrivacyWorker.class);
    private final PrivacyLifecycleService lifecycle;
    private final ServiceAccountRepository accounts;
    private final MediaStorageService media;
    private final SupabaseAccountAdmin authAdmin;
    private final SubscriptionService subscriptions;
    private final KakaoLinkService kakao;
    @Scheduled(fixedDelayString = "${app.privacy.sweep-ms:60000}", initialDelayString = "${app.privacy.sweep-ms:60000}")
    public void sweep() {
        if (!lifecycle.enabled()) return;
        for (var account : accounts.findByStatus("DELETING")) {
            try {
                kakao.unlinkForWithdrawal(account.getUserId());
                subscriptions.withAccountLock(account.getUserId(), () -> lifecycle.cleanAccount(account.getUserId()));
            }
            catch (RuntimeException e) { log.warn("Account cleanup pending; operator review of deletion queue required."); }
        }
        try { lifecycle.cleanEndedProjects(); }
        catch (RuntimeException e) { log.warn("Project retention cleanup pending; retrying next sweep."); }
        for (var job : lifecycle.files()) {
            try { Files.deleteIfExists(media.resolve(job.getPath())); lifecycle.fileCompleted(job.getId()); }
            catch (Exception e) { log.warn("Media deletion pending; retrying next sweep."); }
        }
        for (var account : accounts.findByStatus("DELETING_AUTH")) {
            try { authAdmin.delete(account.getUserId()); lifecycle.completeDeletion(account.getUserId()); }
            catch (RuntimeException e) { log.warn("Authentication deletion pending; retrying next sweep."); }
        }
    }
}
