package com.teample.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="rate_windows") @Getter @Setter @NoArgsConstructor
public class RateWindow {
    @Id private String id;
    private long windowStart;
    private int hits;
}

