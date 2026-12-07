package com.teample.service;

import com.teample.entity.*;
import com.teample.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;

@Service @RequiredArgsConstructor
public class AccountPolicyService {
    // Immutable document snapshot: frontend/src/lib/legal-policy.ts and the public version route.
    public static final String VERSION = "2026-12-07";
    private final ServiceAccountRepository accounts;
    private final ConsentEventRepository events;

    public record Acceptance(String version, boolean terms, boolean privacy, boolean age14, boolean marketing) {}
    public record Status(String status, boolean needsConsent, boolean marketing, String version) {}

    @Transactional(readOnly = true)
    public Status status(String userId) {
        ServiceAccount account = accounts.findById(userId).orElse(null);
        if (account == null) return new Status("PENDING", true, false, VERSION);
        return new Status(account.getStatus(), !isCurrent(account), account.isMarketing(), VERSION);
    }

    public static boolean isCurrent(ServiceAccount account) {
        return "ACTIVE".equals(account.getStatus()) && account.isAgeConfirmed()
                && VERSION.equals(account.getTermsVersion()) && VERSION.equals(account.getPrivacyVersion());
    }

    @Transactional
    public Status accept(String userId, Acceptance input) {
        if (input == null || !input.terms() || !input.privacy() || !input.age14())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "만 14세 이상 확인 및 필수 동의가 필요합니다.");
        if (!VERSION.equals(input.version()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "약관이 변경되었습니다. 새로고침 후 확인해 주세요.");
        ServiceAccount account = accounts.findById(userId).orElseGet(() -> {
            ServiceAccount fresh = new ServiceAccount(); fresh.setUserId(userId); return fresh;
        });
        if (account.getStatus().startsWith("DELET"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "탈퇴한 계정은 이용할 수 없습니다.");
        // A retried signup must not turn a later marketing withdrawal back into consent.
        if (isCurrent(account)) return status(userId);
        LocalDateTime now = AppClock.now();
        record(userId, "TERMS", true, now);
        record(userId, "PRIVACY_COLLECTION", true, now);
        record(userId, "AGE_14", true, now);
        record(userId, "MARKETING_EMAIL", input.marketing(), now);
        account.setStatus("ACTIVE"); account.setAgeConfirmed(true);
        account.setTermsVersion(VERSION); account.setPrivacyVersion(VERSION);
        account.setMarketing(input.marketing()); account.setAcceptedAt(now);
        accounts.save(account);
        return new Status("ACTIVE", false, account.isMarketing(), VERSION);
    }

    @Transactional
    public Status marketing(String userId, boolean enabled) {
        ServiceAccount account = accounts.findById(userId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.FORBIDDEN, "가입 동의가 필요합니다."));
        if (!isCurrent(account)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "가입 동의가 필요합니다.");
        if (account.isMarketing() != enabled) {
            record(userId, "MARKETING_EMAIL", enabled, AppClock.now());
            account.setMarketing(enabled);
        }
        return new Status("ACTIVE", false, enabled, VERSION);
    }

    private void record(String userId, String item, boolean agreed, LocalDateTime now) {
        ConsentEvent event = new ConsentEvent();
        event.setUserId(userId); event.setItem(item); event.setAgreed(agreed);
        event.setDocumentVersion(VERSION); event.setRecordedAt(now); events.save(event);
    }
}
