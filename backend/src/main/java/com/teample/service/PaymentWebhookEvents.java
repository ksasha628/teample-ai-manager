package com.teample.service;

import com.teample.entity.PaymentWebhookEvent;
import jakarta.persistence.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentWebhookEvents {
    @PersistenceContext private EntityManager em;

    @Transactional
    public boolean begin(String key, String type, String order) {
        String sql = em.getEntityManagerFactory().unwrap(org.hibernate.engine.spi.SessionFactoryImplementor.class)
                .getJdbcServices().getDialect().getClass().getSimpleName().contains("H2")
                ? "merge into payment_webhook_events(id,event_key,event_type,order_fingerprint,outcome,received_at) key(event_key) select :id,:key,:type,:order,'RECEIVED',:now where not exists (select 1 from payment_webhook_events where event_key=:key)"
                : "insert into payment_webhook_events(id,event_key,event_type,order_fingerprint,outcome,received_at) values (:id,:key,:type,:order,'RECEIVED',:now) on conflict (event_key) do nothing";
        int inserted = em.createNativeQuery(sql)
                .setParameter("id", java.util.UUID.randomUUID().toString()).setParameter("key", key)
                .setParameter("type", type).setParameter("order", order == null ? null : RuntimeLock.hash(order))
                .setParameter("now", AppClock.now()).executeUpdate();
        if (inserted == 1) return true;
        PaymentWebhookEvent existing = em.createQuery("select e from PaymentWebhookEvent e where e.eventKey=:key", PaymentWebhookEvent.class)
                .setParameter("key", key).setLockMode(LockModeType.PESSIMISTIC_WRITE).getSingleResult();
        return "RECEIVED".equals(existing.getOutcome()) || "RETRYABLE".equals(existing.getOutcome());
    }

    @Transactional
    public void finish(String key, String outcome, String detail) {
        PaymentWebhookEvent event = em.createQuery("select e from PaymentWebhookEvent e where e.eventKey=:key", PaymentWebhookEvent.class)
                .setParameter("key", key).getSingleResult();
        event.setOutcome(outcome); event.setDetail(detail == null ? null : detail.substring(0, Math.min(255, detail.length())));
        event.setProcessedAt(AppClock.now());
    }
}
