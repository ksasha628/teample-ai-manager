package com.teample.security;
import com.teample.service.AccountPolicyService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
class AccountAccessFilterTest {
    final AccountPolicyService policy = mock(AccountPolicyService.class);
    final AccountAccessFilter filter = new AccountAccessFilter(policy);
    final FilterChain chain = mock(FilterChain.class);
    @Test void blocksUnconsentedProjectApisButAllowsOnboarding() throws Exception {
        when(policy.status("user")).thenReturn(new AccountPolicyService.Status("PENDING", true, false, AccountPolicyService.VERSION));
        var request = request("/api/projects"); var response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain); assertThat(response.getStatus()).isEqualTo(428); verifyNoInteractions(chain);
        var onboard = request("/api/me/account/consents"); var ok = new MockHttpServletResponse();
        filter.doFilter(onboard, ok, chain); verify(chain).doFilter(onboard, ok);
    }
    @Test void blocksWithdrawnUserEvenWithValidJwt() throws Exception {
        when(policy.status("user")).thenReturn(new AccountPolicyService.Status("DELETING", true, false, AccountPolicyService.VERSION));
        var response = new MockHttpServletResponse(); filter.doFilter(request("/api/projects/p/minutes"), response, chain);
        assertThat(response.getStatus()).isEqualTo(403); verifyNoInteractions(chain);
    }
    @Test void currentMemberContinuesToExistingAuthorizationChecks() throws Exception {
        when(policy.status("user")).thenReturn(new AccountPolicyService.Status("ACTIVE", false, false, AccountPolicyService.VERSION));
        var request = request("/api/projects/p/todos"); var response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain); verify(chain).doFilter(request, response);
    }
    @Test void publicHealthDoesNotRequireConsent() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/health"); var response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain); verify(chain).doFilter(request, response); verifyNoInteractions(policy);
    }
    private MockHttpServletRequest request(String path) {
        var request = new MockHttpServletRequest("POST", path);
        request.setAttribute(SupabaseAuthenticationFilter.AUTHENTICATED_USER_ATTRIBUTE, new AuthenticatedUser("user", "same-name", null));
        return request;
    }
}
