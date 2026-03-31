package com.B0cka.ege.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "variant_answers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VariantAnswerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long submissionId;

    private String externalId;

    private Boolean correct;
}