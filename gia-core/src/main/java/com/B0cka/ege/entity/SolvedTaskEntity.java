package com.B0cka.ege.entity;

import com.B0cka.ege.enums.TaskMode;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "solved_tasks", indexes = {
        @Index(name = "idx_solved_user", columnList = "user_id"),
        @Index(name = "idx_solved_answered_at", columnList = "solved_at")
})
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Data
public class SolvedTaskEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private String userId;

    @Column(name = "task_id", nullable = false)
    private Long taskId;

    @Column(name = "external_id")
    private String externalId;

    private String userAnswer;

    private boolean myself;

    private Boolean correct;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 8)
    @Builder.Default
    private TaskMode mode = TaskMode.BANK;

    @Column(name = "recommendation_reason", length = 16)
    private String recommendationReason;

    @Column(name = "solved_at", nullable = false)
    private LocalDateTime answeredAt;
}