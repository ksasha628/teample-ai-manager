package com.teample.security;

import com.teample.service.AccountPolicyService;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.Set;

@Component @Order(Ordered.HIGHEST_PRECEDENCE + 11) @RequiredArgsConstructor
public class AccountAccessFilter extends OncePerRequestFilter {
    private final AccountPolicyService policy;
    private static final Set<String> PUBLIC = Set.of("/api/health", "/api/auth/admin/verify", "/api/payments/webhook");
    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return "OPTIONS".equals(request.getMethod()) || !path.startsWith("/api/") || PUBLIC.contains(path);
    }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (Boolean.TRUE.equals(request.getAttribute(SupabaseAuthenticationFilter.ADMIN_TEST_USER_ATTRIBUTE))) {
            chain.doFilter(request, response); return;
        }
        Object resolved = request.getAttribute(SupabaseAuthenticationFilter.AUTHENTICATED_USER_ATTRIBUTE);
        if (!(resolved instanceof AuthenticatedUser user)) { deny(response, 401, "LOGIN_REQUIRED"); return; }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        var state = policy.status(user.authUserId());
        if ("SUSPENDED".equals(state.status()) && !path.equals("/api/me/account") && !path.startsWith("/api/me/support")) {
            deny(response, 403, "ACCOUNT_SUSPENDED"); return;
        }
        if (state.status().startsWith("DELET") && !path.equals("/api/me/account")) {
            deny(response, 403, "ACCOUNT_DELETED"); return;
        }
        boolean onboarding = path.equals("/api/auth/me") || path.equals("/api/me/account")
                || path.equals("/api/me/account/consents") || path.equals("/api/me/account/deletion");
        if (state.needsConsent() && !onboarding) { deny(response, 428, "CONSENT_REQUIRED"); return; }
        chain.doFilter(request, response);
    }
    private void deny(HttpServletResponse response, int status, String code) throws IOException {
        response.setStatus(status); response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + code + "\"}");
    }
}
