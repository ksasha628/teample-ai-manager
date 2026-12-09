package com.teample.service;
import com.teample.entity.RateWindow;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
@Service @RequiredArgsConstructor
public class RateLimitService {
    @PersistenceContext private EntityManager em;
    private final RuntimeLock lock;
    public boolean allow(String identity, int limit) {
        String id = RuntimeLock.hash(identity);
        return lock.run("rate:" + id, () -> {
            long window = System.currentTimeMillis() / 60000;
            var row = em.find(RateWindow.class, id);
            if (row == null) { row = new RateWindow(); row.setId(id); em.persist(row); }
            if (row.getWindowStart() != window) { row.setWindowStart(window); row.setHits(0); }
            if (row.getHits() >= limit) return false;
            row.setHits(row.getHits() + 1); return true;
        });
    }
}
