package com.teample.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="payment_webhook_events") @Getter @Setter @NoArgsConstructor
public class PaymentWebhookEvent {
    @Id private String id;
    @Column(nullable=false, unique=true) private String eventKey;
    @Column(nullable=false) private String eventType;
    private String orderFingerprint;
    @Column(nullable=false) private String outcome;
    @Column(nullable=false) private LocalDateTime receivedAt;
    private LocalDateTime processedAt;
    private String detail;
}
