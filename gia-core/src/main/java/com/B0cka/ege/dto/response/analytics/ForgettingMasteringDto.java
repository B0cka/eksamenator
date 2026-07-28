package com.B0cka.ege.dto.response.analytics;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ForgettingMasteringDto {
    private Long totalAttempts;
    private Long correctCount;
}
