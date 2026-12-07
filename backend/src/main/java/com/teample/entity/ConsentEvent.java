package com.teample.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name = "consent_events")
@Getter @Setter @NoArgsConstructor
public class ConsentEvent {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private String id;
    @Column(nullable = false) private String userId;
    @Column(nullable = false) private String item;
    @Column(nullable = false) private String documentVersion;
    @Column(nullable = false) private boolean agreed;
    @Column(nullable = false) private LocalDateTime recordedAt;
}
