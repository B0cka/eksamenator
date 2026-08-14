package com.B0cka.solver.dto;

import com.B0cka.common.dto.FipiImageDto;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BatchDto {
    private String externalId;
    private String formulation;
    private String taskText;
    private String questions;
    private String answer;
    private String taskType;
    private String solutionHtml;
    private String questionHtml;
    private String subject;
    private List<FipiImageDto> images;
}