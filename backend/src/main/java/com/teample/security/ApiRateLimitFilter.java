package com.teample.security;
import com.teample.service.RateLimitService;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
@Component @Order(Ordered.HIGHEST_PRECEDENCE + 12)
public class ApiRateLimitFilter extends OncePerRequestFilter {
    private final RateLimitService limits;
    private final int perMinute;
    public ApiRateLimitFilter(RateLimitService limits, @Value("${app.rate-limit.requests-per-minute:120}") int perMinute) { this.limits=limits; this.perMinute=perMinute; }
    @Override protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath()+"/api/") || "OPTIONS".equals(request.getMethod())
                || request.getRequestURI().endsWith("/api/health");
    }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws IOException, ServletException {
        // Remote address must be normalized by a trusted ingress; never accept arbitrary forwarding headers here.
        Object principal = request.getAttribute(SupabaseAuthenticationFilter.AUTHENTICATED_USER_ATTRIBUTE);
        String ip = request.getRemoteAddr(); // Use only the connector's resolved address; do not trust client-supplied X-Forwarded-For.
        boolean allowed = limits.allow("ip:"+ip, perMinute);
        if (principal instanceof AuthenticatedUser user)
            allowed = allowed && limits.allow("user:"+user.authUserId(), perMinute);
        if (!allowed) {
            response.setStatus(429); response.setHeader("Retry-After", "60"); response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Too many requests. Retry later.\"}"); return;
        }
        chain.doFilter(request,response);
    }
}
