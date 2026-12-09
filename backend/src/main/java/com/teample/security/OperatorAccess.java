package com.teample.security;
import com.teample.service.PlanService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
@Component @RequiredArgsConstructor
public class OperatorAccess {
    private final PlanService plans;
    public AuthenticatedUser user(HttpServletRequest request) {
        if (request.getAttribute(SupabaseAuthenticationFilter.AUTHENTICATED_USER_ATTRIBUTE) instanceof AuthenticatedUser user) return user;
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    }
    public String require(HttpServletRequest request) {
        var user = user(request);
        if (!plans.isPlanAdmin(user, Boolean.TRUE.equals(request.getAttribute(SupabaseAuthenticationFilter.ADMIN_TEST_USER_ATTRIBUTE))))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return user.authUserId();
    }
}
