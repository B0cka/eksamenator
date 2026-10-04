package com.B0cka.ege.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "app_events", indexes = {
        @Index(name = "idx_app_events_type", columnList = "event_type"),
        @Index(name = "idx_app_events_created_at", columnList = "created_at"),
        @Index(name = "idx_app_events_user", columnList = "user_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Column(name = "user_id")
    private String userId;

    @Column(name = "grade")
    private Long grade;

    @Column(name = "subject")
    private String subject;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "properties", columnDefinition = "TEXT")
    private String properties;
}