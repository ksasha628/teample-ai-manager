package com.teample.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
@Entity @Table(name = "privacy_file_jobs", uniqueConstraints = @UniqueConstraint(name = "uq_privacy_file_jobs_path", columnNames = "path")) @Getter @Setter @NoArgsConstructor
public class PrivacyFileJob {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private String id;
    @Column(nullable = false, length = 1000) private String path;
    private String accountId;
    @Column(nullable = false) private int attempts;
    private LocalDateTime nextAttemptAt;
    private LocalDateTime lastAttemptAt;
    private String lastError;
    @Column(nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
}
