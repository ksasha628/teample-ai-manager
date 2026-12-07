package com.teample.service;

import com.teample.entity.Minutes;
import com.teample.entity.Project;
import com.teample.repository.MinutesRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회의록 저장과 업무 동기화를 한 트랜잭션으로 묶는다.
 * Claude 호출은 이 바깥에서 끝내고 결과만 넘기므로 AI 응답을 기다리는 동안 DB 커넥션을 잡지 않는다.
 */
@Service
@RequiredArgsConstructor
public class MinutesStore {

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    private final MinutesRepository minutesRepository;
    private final ProjectTodoService projectTodoService;
    private final TodoProgressSyncService todoProgressSyncService;

    @Transactional
    public Minutes saveAndSync(Project project, Minutes minutes) {
        // Recheck after the external AI call; retention/withdrawal may have removed the project.
        if (entityManager != null) {
            Project current = entityManager.find(Project.class, project.getId(), jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
            if (current == null || current.blocksNewMinutes(AppClock.today()) || current.getSourcesDeletedAt() != null)
                throw new IllegalStateException("종료되거나 삭제된 프로젝트에는 회의록을 저장할 수 없습니다.");
            project = current;
            minutes.setProject(current);
        }
        Minutes saved = minutesRepository.save(minutes);
        todoProgressSyncService.syncMinutes(project, saved);
        projectTodoService.synchronizeFromMinutes(saved);
        return saved;
    }
}
