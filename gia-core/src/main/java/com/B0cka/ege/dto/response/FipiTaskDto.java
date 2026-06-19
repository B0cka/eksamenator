package com.B0cka.ege.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FipiTaskDto {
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