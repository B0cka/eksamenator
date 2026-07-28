package com.B0cka.ege.dto.request;

import com.B0cka.ege.enums.ActivityEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ActivityAnal {

    private ActivityEnum activityEnum;
    private LocalDate solvedTime;

}
