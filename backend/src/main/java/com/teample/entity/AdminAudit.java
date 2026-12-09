package com.teample.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name = "admin_audits") @Getter @Setter @NoArgsConstructor
public class AdminAudit {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private String id;
    @Column(nullable = false) private String actor;
    @Column(nullable = false) private String action;
    @Column(nullable = false) private String target;
    @Column(nullable = false) private String result;
    @Column(length = 500) private String reason;
    @Column(nullable = false) private LocalDateTime performedAt = LocalDateTime.now();
}
