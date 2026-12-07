package com.teample.controller;

import com.teample.security.*;
import com.teample.service.*;
import com.teample.repository.ConsentEventRepository;
import com.teample.entity.ConsentEvent;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;

@RestController @RequestMapping("/api/me/account") @RequiredArgsConstructor
public class AccountController {
    private final AccountPolicyService policy;
    private final PrivacyLifecycleService lifecycle;
    private final SupabaseAuthService auth;
    private final SupabaseAccountAdmin admin;
    private final ConsentEventRepository events;
    private final SubscriptionService subscriptions;
    private AuthenticatedUser user(HttpServletRequest request) {
        Object value = request.getAttribute(SupabaseAuthenticationFilter.AUTHENTICATED_USER_ATTRIBUTE);
        if (!(value instanceof AuthenticatedUser user) || user.authUserId().startsWith("admin-test:"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "실제 회원 계정에서 이용해 주세요.");
        return user;
    }
    @GetMapping public AccountPolicyService.Status status(HttpServletRequest request) { return policy.status(user(request).authUserId()); }
    @GetMapping("/consents") public List<ConsentEvent> history(HttpServletRequest request) { return events.findByUserIdOrderByRecordedAtAsc(user(request).authUserId()); }
    @PostMapping("/consents") public AccountPolicyService.Status accept(HttpServletRequest request, @RequestBody AccountPolicyService.Acceptance input) {
        return policy.accept(user(request).authUserId(), input);
    }
    public record Marketing(boolean enabled) {}
    @PutMapping("/marketing") public AccountPolicyService.Status marketing(HttpServletRequest request, @RequestBody Marketing input) {
        return policy.marketing(user(request).authUserId(), input.enabled());
    }
    @GetMapping("/deletion") public Map<String, Object> preview(HttpServletRequest request) {
        return Map.of("enabled", lifecycle.enabled() && admin.configured(), "projects", lifecycle.owned(user(request).authUserId()));
    }
    public record Deletion(boolean confirmSingleProjects) {}
    @PostMapping("/deletion") public ResponseEntity<Map<String, String>> delete(HttpServletRequest request, @RequestBody Deletion input) {
        AuthenticatedUser user = user(request);
        auth.requireRecentVerification(request);
        if (!admin.configured()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "탈퇴 처리 설정이 준비되지 않았습니다. 고객지원으로 문의해 주세요.");
        subscriptions.withAccountLock(user.authUserId(), () -> lifecycle.requestDeletion(user.authUserId(), input.confirmSingleProjects()));
        return ResponseEntity.accepted().body(Map.of("status", "DELETING"));
    }
}
