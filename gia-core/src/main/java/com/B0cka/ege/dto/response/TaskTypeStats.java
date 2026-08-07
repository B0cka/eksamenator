package com.B0cka.ege.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskTypeStats {
    private String type;
    private Long totalCount;
    private Long solvedCount;
    private Long unsolvedCount;

    /**
     * Процент решённых задач (0-100).
     */
    public double getSolvedPercentage() {
        if (totalCount == null || totalCount == 0) return 0.0;
        if (solvedCount == null) return 0.0;
        return Math.round((solvedCount.doubleValue() / totalCount.doubleValue()) * 10000.0) / 100.0;
    }
}