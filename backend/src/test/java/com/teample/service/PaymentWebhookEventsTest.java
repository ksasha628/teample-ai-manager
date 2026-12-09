package com.teample.service;

import com.teample.entity.PaymentWebhookEvent;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class PaymentWebhookEventsTest {
    @Autowired PaymentWebhookEvents events;
    @PersistenceContext EntityManager em;

    @Test
    @Transactional
    void suppressesDuplicateWhileProcessingAndAllowsExplicitRetry() {
        String key = "test-webhook-" + java.util.UUID.randomUUID();

        assertThat(events.begin(key, "PAYMENT_STATUS_CHANGED", "order-private")).isTrue();
        assertThat(events.begin(key, "PAYMENT_STATUS_CHANGED", "order-private")).isFalse();
        PaymentWebhookEvent row = em.createQuery("select e from PaymentWebhookEvent e where e.eventKey=:key", PaymentWebhookEvent.class)
                .setParameter("key", key).getSingleResult();
        assertThat(row.getOutcome()).isEqualTo("PROCESSING");
        assertThat(row.getOrderFingerprint()).isNotEqualTo("order-private");

        events.finish(key, "RETRYABLE", "provider temporarily unavailable");
        assertThat(events.begin(key, "PAYMENT_STATUS_CHANGED", "order-private")).isTrue();
        em.flush();
        assertThat(row.getOutcome()).isEqualTo("PROCESSING");
        assertThat(row.getProcessedAt()).isNull();
    }
}
