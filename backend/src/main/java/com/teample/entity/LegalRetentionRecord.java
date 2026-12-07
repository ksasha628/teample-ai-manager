package com.teample.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
@Entity @Table(name = "legal_retention_records") @Getter @Setter @NoArgsConstructor
public class LegalRetentionRecord {
    @Id private String id;
    @Column(nullable = false, columnDefinition = "text") private String encryptedPayload;
    @Column(nullable = false) private String basis;
    @Column(nullable = false) private LocalDateTime expiresAt;
}
