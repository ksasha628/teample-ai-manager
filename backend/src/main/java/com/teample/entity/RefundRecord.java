package com.teample.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="refund_records") @Getter @Setter @NoArgsConstructor
public class RefundRecord {
    @Id private String id;
    @Column(nullable=false, unique=true) private String paymentId;
    @Column(nullable=false) private String userId;
    @Column(nullable=false) private String actor;
    @Column(nullable=false) private String status;
    @Column(nullable=false, length=500) private String reason;
    private long amount;
    private LocalDateTime completedAt;
    @Column(nullable=false) private LocalDateTime createdAt = LocalDateTime.now();
}

