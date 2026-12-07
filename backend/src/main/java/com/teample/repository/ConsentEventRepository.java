package com.teample.repository;
import com.teample.entity.ConsentEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface ConsentEventRepository extends JpaRepository<ConsentEvent, String> {
    List<ConsentEvent> findByUserIdOrderByRecordedAtAsc(String userId);
}
