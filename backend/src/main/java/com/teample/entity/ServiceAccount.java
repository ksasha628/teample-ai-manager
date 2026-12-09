package com.teample.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "service_accounts")
@Getter @Setter @NoArgsConstructor
public class ServiceAccount {
    @Id private String userId;
    @Version private Long revision;
    @Column(nullable = false) private String status = "PENDING";
    private String termsVersion;
    private String privacyVersion;
    private LocalDateTime acceptedAt;
    @Column(nullable = false) private boolean ageConfirmed;
    @Column(nullable = false) private boolean marketing;
    private LocalDateTime deletionRequestedAt;
    private LocalDateTime deletedAt;
    @Column(nullable = false) private int deletionAttempts;
    private LocalDateTime deletionLastAttemptAt;
    private String deletionLastError;
}
