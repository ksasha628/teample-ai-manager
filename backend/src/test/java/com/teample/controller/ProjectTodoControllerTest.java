package com.teample.controller;

import com.teample.dto.ProjectTodoResponse;
import com.teample.dto.TodoStatusRequest;
import com.teample.entity.TodoStatus;
import com.teample.security.AuthenticatedUser;
import com.teample.security.SupabaseAuthenticationFilter;
import com.teample.service.DashboardService;
import com.teample.service.ProjectMemberService;
import com.teample.service.ProjectTodoService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ProjectTodoControllerTest {
    @Test
    void boardStatusEndpointRejectsMembersWithoutTheirOwnAssignment() {
        var todos = mock(ProjectTodoService.class);
        var dashboard = mock(DashboardService.class);
        var members = mock(ProjectMemberService.class);
        var controller = new ProjectTodoController(todos, dashboard, members);
        var user = new AuthenticatedUser("user-a", "Alice", null);
        var servlet = new MockHttpServletRequest();
        servlet.setAttribute(SupabaseAuthenticationFilter.AUTHENTICATED_USER_ATTRIBUTE, user);
        var request = new TodoStatusRequest();
        request.setStatus(TodoStatus.COMPLETED);
        when(todos.findOne("project", "todo")).thenReturn(ProjectTodoResponse.builder().id("todo").build());
        when(dashboard.updateProgressByTodoAndUser(eq("todo"), eq(user), eq(false), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> controller.updateStatus("project", "todo", request, servlet))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
        verify(todos, never()).updateStatus(anyString(), anyString(), any());
        verify(members).ensureProjectMember("project", user, false);
    }
}
