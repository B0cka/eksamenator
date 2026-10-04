package com.B0cka.ege.entity;

import jakarta.persistence.*;
import lombok.*;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "variants")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VariantEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long grade;
    private String subject;

    @ManyToMany
    @JoinTable(
            name = "variant_tasks",
            joinColumns = @JoinColumn(name = "variant_id"),
            inverseJoinColumns = @JoinColumn(name = "task_id")
    )
    @Builder.Default
    private Set<TaskEntity> taskEntities = new LinkedHashSet<>();
}