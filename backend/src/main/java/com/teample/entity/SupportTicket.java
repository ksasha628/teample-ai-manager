package com.teample.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="support_tickets") @Getter @Setter @NoArgsConstructor
public class SupportTicket {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private String id;
    @Column(nullable=false) private String userId;
    @Column(nullable=false) private String category;
    @Column(nullable=false, length=2000) private String subject;
    @Column(nullable=false, length=10000) private String message;
    @Column(length=10000) private String reply;
    @Column(nullable=false) private String status = "OPEN";
    private String assignedTo;
    private LocalDateTime updatedAt;
    private LocalDateTime identityVerifiedAt;
    @Column(nullable=false) private LocalDateTime createdAt = LocalDateTime.now();
}

