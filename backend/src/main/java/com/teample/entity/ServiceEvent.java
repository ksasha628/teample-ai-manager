package com.teample.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="service_events") @Getter @Setter @NoArgsConstructor
public class ServiceEvent {
    @Id private String id;
    private String userId;
    @Column(nullable=false) private String category;
    @Column(nullable=false, length=2000) private String message;
    private boolean readByUser;
    private int attempts;
    private LocalDateTime deliveredAt;
    private LocalDateTime nextAttemptAt;
    @Column(nullable=false) private LocalDateTime createdAt = LocalDateTime.now();
}

