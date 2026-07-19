package com.B0cka.ege.dto.response.analytics;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@NoArgsConstructor
@AllArgsConstructor
@Builder
@Data
public class TaskDtoForAnal {

    private String type;
    private Long grade;
    private String subjectTag;
    private String wording;
    private Long totalAttempts;
    private Long correctCount;
    private Float successRate;

}
