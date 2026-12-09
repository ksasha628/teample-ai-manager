package com.teample.service;

import com.teample.entity.ServiceEvent;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service @RequiredArgsConstructor
public class ServiceEvents {
    @PersistenceContext private EntityManager em;
    private final RuntimeLock lock;
    public void emit(String key, String userId, String category, String message) {
        lock.run("event:" + RuntimeLock.hash(key), () -> {
            String id = RuntimeLock.hash(key);
            if (em.find(ServiceEvent.class, id) == null) {
                var event = new ServiceEvent(); event.setId(id); event.setUserId(userId);
                event.setCategory(category); event.setMessage(message); em.persist(event);
            }
            return null;
        });
    }
    @Transactional(readOnly=true) public List<ServiceEvent> list(String userId) {
        return em.createQuery("select e from ServiceEvent e where e.userId = :user order by e.createdAt desc", ServiceEvent.class)
                .setParameter("user", userId).setMaxResults(100).getResultList();
    }
    @Transactional public void read(String id, String userId) {
        var event = em.find(ServiceEvent.class, id);
        if (event != null && userId.equals(event.getUserId())) event.setReadByUser(true);
    }
}
