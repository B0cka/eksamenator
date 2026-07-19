package com.B0cka.ege.repository;

import java.time.LocalDateTime;

public interface ForgettingStatsProjection {
    String getTaskType();
    Long getGrade();
    String getSubject();
    Long getTotalAttempts();
    Long getCorrectCount();
    LocalDateTime getLastSolvedAt();
}