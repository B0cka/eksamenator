package com.B0cka.common.dto;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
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
    private List<FipiImageDto> images;
    private String questionHtml;
    private FipiAnswerType answerType;
}