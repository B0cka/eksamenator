package com.B0cka.ege.dto.response.analytics;

import com.B0cka.ege.enums.ActivityEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProgressDto {

    private Long allSolvedTasks;
    private Long solvedLastNDays;
    private Long currentStreak;
    private Map<LocalDate, ActivityEnum> activityMap;
    private MasteringDto masteringDto;

}
