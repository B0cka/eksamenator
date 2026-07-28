package com.B0cka.ege.dto.response.analytics;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ForgettingDto {
    private String type;
    private Long grade;
    private String subjectTag;
    private String wording;
    private Integer daysSinceLastPractice;
    private Float baseAccuracy;
    private Float expectedAccuracy;
}