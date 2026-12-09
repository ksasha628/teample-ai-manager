package com.teample.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="ai_usage") @Getter @Setter @NoArgsConstructor
public class AiUsage {
    @Id private String id;
    private String userId;
    @Column(nullable=false) private String kind;
    private String projectId;
    @Column(unique=true) private String requestKey;
    private String inputFingerprint;
    @Column(nullable=false) private String status;
    private String resultId;
    private long inputTokens;
    private long outputTokens;
    private long durationMs;
    private long costMicros;
    private long reservedMicros;
    @Column(nullable=false) private LocalDateTime createdAt = LocalDateTime.now();
}

