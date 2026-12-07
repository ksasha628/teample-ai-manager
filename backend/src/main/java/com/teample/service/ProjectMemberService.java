package com.teample.service;

import com.teample.dto.project.ProjectMemberResponse;
import com.teample.entity.Project;
import com.teample.entity.ProjectMember;
import com.teample.entity.ProjectMemberRole;
import com.teample.repository.ProjectMemberRepository;
import com.teample.repository.ProjectRepository;
import com.teample.repository.TodoMemberProgressRepository;
import com.teample.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 프로젝트 접근 권한은 오직 {@code project_members.user_id}(Supabase sub)로만 판정한다.
 * 이전의 "이름 문자열 매칭" 규칙은 JWT의 사용자 수정 가능 필드에 기대고 있어 제거했다.
 */
@Service
@RequiredArgsConstructor
public class ProjectMemberService {

    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectRepository projectRepository;
    private final TodoMemberProgressRepository todoMemberProgressRepository;
    private final com.teample.repository.ServiceAccountRepository accounts;

    @Transactional
    public void addOwner(Project project, AuthenticatedUser user) {
        if (project == null || user == null) {
            return;
        }
        if (projectMemberRepository.existsByProjectIdAndUserId(project.getId(), user.authUserId())) {
            return;
        }
        projectMemberRepository.save(ProjectMember.builder()
                .project(project)
                .userId(user.authUserId())
                .displayName(resolveDisplayName(user))
                .role(ProjectMemberRole.OWNER)
                .build());
    }

    @Transactional(readOnly = true)
    public Optional<List<ProjectMemberResponse>> findProjectMembers(
            String projectId,
            AuthenticatedUser currentUser,
            boolean admin
    ) {
        Project project = projectRepository.findById(projectId)
                .orElse(null);
        if (project == null) {
            return Optional.empty();
        }
        ensureProjectMember(project, currentUser, admin);
        return Optional.of(projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId).stream()
                .map(ProjectMemberResponse::from)
                .toList());
    }

    @Transactional
    public void removeMember(
            String projectId,
            String targetUserId,
            AuthenticatedUser requester,
            boolean admin
    ) {
        Project project = requireAccountManagedProject(projectId);
        ensureProjectOwner(project, requester, admin);

        ProjectMember target = projectMemberRepository.findByProjectIdAndUserId(projectId, targetUserId)
                .orElseThrow(() -> new ProjectMemberNotFoundException("Project member not found."));
        if (requester != null && target.getUserId().equals(requester.authUserId())) {
            throw new ProjectMemberConflictException("Use the leave project action to remove your own membership.");
        }
        if (target.getRole() == ProjectMemberRole.OWNER) {
            throw new ProjectMemberConflictException("Project owners cannot be removed.");
        }

        deactivateTodoProgress(projectId, target);
        projectMemberRepository.deleteByProjectIdAndUserId(projectId, target.getUserId());
    }

    /** OWNER가 다른 MEMBER에게 소유권을 넘긴다. 넘긴 사람은 MEMBER가 되어 이후 프로젝트를 나갈 수 있다. */
    @Transactional
    public void transferOwnership(String projectId, String targetUserId, AuthenticatedUser requester, boolean admin) {
        if (accounts.findById(targetUserId).map(a -> a.getStatus().startsWith("DELET")).orElse(false))
            throw new ProjectMemberConflictException("탈퇴 처리 중인 회원에게 소유권을 이전할 수 없습니다.");
        Project project = requireAccountManagedProject(projectId);
        ensureProjectOwner(project, requester, admin);

        ProjectMember target = projectMemberRepository.findByProjectIdAndUserId(projectId, targetUserId)
                .orElseThrow(() -> new ProjectMemberNotFoundException("Project member not found."));
        if (target.getRole() == ProjectMemberRole.OWNER) {
            throw new ProjectMemberConflictException("This member is already the project owner.");
        }
        if (requester != null && !admin) {
            ProjectMember current = projectMemberRepository.findByProjectIdAndUserId(projectId, requester.authUserId())
                    .orElseThrow(() -> new ProjectMemberNotFoundException("Project membership not found."));
            current.setRole(ProjectMemberRole.MEMBER);
            projectMemberRepository.save(current);
        } else {
            // 관리자 테스트 인증은 멤버십 행이 없으므로 기존 OWNER 전원을 MEMBER로 내린다.
            projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId).stream()
                    .filter(member -> member.getRole() == ProjectMemberRole.OWNER)
                    .forEach(member -> {
                        member.setRole(ProjectMemberRole.MEMBER);
                        projectMemberRepository.save(member);
                    });
        }
        target.setRole(ProjectMemberRole.OWNER);
        projectMemberRepository.save(target);
    }

    @Transactional
    public void leaveProject(String projectId, AuthenticatedUser user) {
        Project project = requireAccountManagedProject(projectId);
        if (user == null) {
            throw new ProjectMemberNotFoundException("Project membership not found.");
        }

        ProjectMember membership = projectMemberRepository.findByProjectIdAndUserId(projectId, user.authUserId())
                .orElseThrow(() -> new ProjectMemberNotFoundException("Project membership not found."));
        if (membership.getRole() == ProjectMemberRole.OWNER) {
            throw new ProjectMemberConflictException(
                    "Project owner cannot leave the project. Delete the project or transfer ownership first."
            );
        }

        deactivateTodoProgress(projectId, membership);
        projectMemberRepository.deleteByProjectIdAndUserId(projectId, membership.getUserId());
    }

    @Transactional(readOnly = true)
    public void ensureProjectMember(String projectId, AuthenticatedUser user, boolean admin) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found."));
        ensureProjectMember(project, user, admin);
    }

    @Transactional(readOnly = true)
    public void ensureProjectMember(Project project, AuthenticatedUser user, boolean admin) {
        if (canAccessProject(project, user, admin)) {
            return;
        }
        throw new ProjectMemberAccessDeniedException("Only project members can access this project.");
    }

    @Transactional(readOnly = true)
    public boolean canAccessProject(Project project, AuthenticatedUser user, boolean admin) {
        return admin || isProjectMember(project, user);
    }

    @Transactional(readOnly = true)
    public void ensureProjectOwner(String projectId, AuthenticatedUser user, boolean admin) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found."));
        ensureProjectOwner(project, user, admin);
    }

    @Transactional(readOnly = true)
    public void ensureProjectOwner(Project project, AuthenticatedUser user, boolean admin) {
        if (admin) {
            return;
        }
        if (user == null || project == null || project.getId() == null) {
            throw new ProjectMemberAccessDeniedException("Only project owners can manage this project.");
        }
        if (projectMemberRepository.existsByProjectIdAndUserIdAndRole(
                project.getId(), user.authUserId(), ProjectMemberRole.OWNER)) {
            return;
        }
        throw new ProjectMemberAccessDeniedException("Only project owners can manage this project.");
    }

    @Transactional(readOnly = true)
    public boolean isProjectMember(String projectId, AuthenticatedUser user) {
        if (user == null) {
            return false;
        }
        return projectRepository.findById(projectId)
                .map(project -> isProjectMember(project, user))
                .orElse(false);
    }

    private boolean isProjectMember(Project project, AuthenticatedUser user) {
        if (user == null || project == null || project.getId() == null) {
            return false;
        }
        return projectMemberRepository.existsByProjectIdAndUserId(project.getId(), user.authUserId());
    }

    private Project requireAccountManagedProject(String projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found."));
        if (!projectMemberRepository.existsByProjectId(projectId)) {
            throw new ProjectMemberConflictException(
                    "Member management is unavailable for projects without account memberships."
            );
        }
        return project;
    }

    /** 진행률 행은 계정 ID(sub)로 묶인다. 표시 이름으로 저장된 옛 행도 함께 비활성화한다. */
    private void deactivateTodoProgress(String projectId, ProjectMember member) {
        todoMemberProgressRepository.findByProjectIdAndUserId(projectId, member.getUserId())
                .forEach(progress -> progress.setAssigned(false));
        if (member.getDisplayName() != null && !member.getDisplayName().equals(member.getUserId())) {
            todoMemberProgressRepository.findByProjectIdAndUserId(projectId, member.getDisplayName())
                    .forEach(progress -> progress.setAssigned(false));
        }
    }

    private String resolveDisplayName(AuthenticatedUser user) {
        if (user.memberKey() != null && !user.memberKey().isBlank()) {
            return user.memberKey().trim();
        }
        if (user.email() != null && !user.email().isBlank()) {
            return user.email().trim();
        }
        return user.authUserId();
    }

    public static class ProjectMemberAccessDeniedException extends RuntimeException {
        public ProjectMemberAccessDeniedException(String message) {
            super(message);
        }
    }

    public static class ProjectNotFoundException extends RuntimeException {
        public ProjectNotFoundException(String message) {
            super(message);
        }
    }

    public static class ProjectMemberNotFoundException extends RuntimeException {
        public ProjectMemberNotFoundException(String message) {
            super(message);
        }
    }

    public static class ProjectMemberConflictException extends RuntimeException {
        public ProjectMemberConflictException(String message) {
            super(message);
        }
    }
}
