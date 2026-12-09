package com.teample.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="storage_reservations") @Getter @Setter @NoArgsConstructor
public class StorageReservation {
    @Id private String id;
    @Column(nullable=false) private String userId;
    private String path;
    private long bytes;
    @Column(nullable=false) private LocalDateTime createdAt = LocalDateTime.now();
}

