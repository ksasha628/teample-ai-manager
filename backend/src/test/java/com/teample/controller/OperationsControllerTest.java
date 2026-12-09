package com.teample.controller;

import com.teample.security.AuthenticatedUser;
import com.teample.security.SupabaseAuthenticationFilter;
import com.teample.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class OperationsControllerTest {
    @Test void rejectsAnonymousAndOrdinaryUsersBeforeReadingOperations() {
        var plans = mock(PlanService.class);
        var operations = mock(OperationsService.class);
        var controller = new OperationsController(plans, operations, mock(PrivacyLifecycleService.class),
                mock(SubscriptionService.class), mock(SupabaseAccountAdmin.class), mock(KakaoLinkService.class));
        var request = new MockHttpServletRequest();
        assertThatThrownBy(() -> controller.files(request)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("401");
        request.setAttribute(SupabaseAuthenticationFilter.AUTHENTICATED_USER_ATTRIBUTE, new AuthenticatedUser("user", "member", "mail@example.test"));
        assertThatThrownBy(() -> controller.deletions(request)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
        verifyNoInteractions(operations);
    }

    @Test void recordsAuthenticatedOperatorOnRetry() {
        var plans = mock(PlanService.class);
        var operations = mock(OperationsService.class);
        var controller = new OperationsController(plans, operations, mock(PrivacyLifecycleService.class),
                mock(SubscriptionService.class), mock(SupabaseAccountAdmin.class), mock(KakaoLinkService.class));
        var request = new MockHttpServletRequest();
        var user = new AuthenticatedUser("operator", "member", "mail@example.test");
        request.setAttribute(SupabaseAuthenticationFilter.AUTHENTICATED_USER_ATTRIBUTE, user);
        when(plans.isPlanAdmin(user, false)).thenReturn(true);
        controller.retryFile("file-job", request);
        verify(operations).retryFile("file-job", "operator");
    }
}
