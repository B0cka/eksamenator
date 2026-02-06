package com.B0cka.ege.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "solved_tasks", indexes = {
        @Index(name = "idx_solved_user", columnList = "userId")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SolvedTaskEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String userId;

    @Column(nullable = false)
    private Long taskId;
}