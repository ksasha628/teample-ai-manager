package com.teample.controller;

import com.teample.entity.*;
import com.teample.security.*;
import com.teample.service.*;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController @RequestMapping("/api/admin/operations") @RequiredArgsConstructor
public class OperationsController {
    private final PlanService plans;
    private final OperationsService operations;
    private final PrivacyLifecycleService lifecycle;
    private final SubscriptionService subscriptions;
    private final SupabaseAccountAdmin auth;
    private final KakaoLinkService kakao;

    private String actor(HttpServletRequest request) {
        Object value = request.getAttribute(SupabaseAuthenticationFilter.AUTHENTICATED_USER_ATTRIBUTE);
        if (!(value instanceof AuthenticatedUser user)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        boolean test = Boolean.TRUE.equals(request.getAttribute(SupabaseAuthenticationFilter.ADMIN_TEST_USER_ATTRIBUTE));
        if (!plans.isPlanAdmin(user, test)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return user.authUserId();
    }
    @GetMapping("/deletions") public List<ServiceAccount> deletions(HttpServletRequest request) {
        actor(request); return operations.deletions();
    }
    @GetMapping("/files") public List<PrivacyFileJob> files(HttpServletRequest request) {
        actor(request); return operations.files();
    }
    @GetMapping("/audits") public List<AdminAudit> audits(HttpServletRequest request) {
        actor(request); return operations.audits();
    }
    @PostMapping("/files/{id}/retry") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retryFile(@PathVariable String id, HttpServletRequest request) {
        operations.retryFile(id, actor(request));
    }
    @PostMapping("/deletions/{id}/retry") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retryAccount(@PathVariable String id, HttpServletRequest request) {
        String actor = actor(request);
        if (!lifecycle.enabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        var account = operations.deletions().stream().filter(a -> id.equals(a.getUserId())).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        operations.audit(actor, "ACCOUNT_RETRY", id, "STARTED");
        try {
            if ("DELETING".equals(account.getStatus())) {
                kakao.unlinkForWithdrawal(id);
                subscriptions.withAccountLock(id, () -> lifecycle.cleanAccount(id));
            } else {
                auth.delete(id); lifecycle.completeDeletion(id);
            }
            operations.audit(actor, "ACCOUNT_RETRY", id, "STEP_COMPLETED");
        } catch (RuntimeException e) {
            lifecycle.accountFailed(id, "MANUAL_RETRY_FAILED");
            operations.audit(actor, "ACCOUNT_RETRY", id, "FAILED");
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "재처리에 실패했습니다. 운영 작업 목록을 확인해 주세요.");
        }
    }
}
