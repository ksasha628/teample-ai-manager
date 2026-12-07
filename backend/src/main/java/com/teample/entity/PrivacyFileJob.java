package com.teample.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
@Entity @Table(name = "privacy_file_jobs") @Getter @Setter @NoArgsConstructor
public class PrivacyFileJob {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private String id;
    @Column(nullable = false, length = 1000) private String path;
    private String accountId;
    @Column(nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
}
