package com.B0cka.solver.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TaskDto {

    private Long id;
    private Long grade;

    private String subject;
    private String externalId;

    private String formulation;
    private String taskText;
    private String questions;

    private String answer;
    private String taskType;
    private String solutionHtml;
    private String source;
}