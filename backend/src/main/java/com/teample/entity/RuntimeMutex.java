package com.teample.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="runtime_mutexes") @Getter @Setter @NoArgsConstructor
public class RuntimeMutex {
    @Id private String id;
}

