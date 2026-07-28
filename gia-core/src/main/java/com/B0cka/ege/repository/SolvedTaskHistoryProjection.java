package com.B0cka.ege.repository;

import java.time.LocalDateTime;

public interface SolvedTaskHistoryProjection {
    String getExternalId();
    Boolean getCorrect();
    LocalDateTime getAnsweredAt();
    Long getGrade();
    String getSubject();
    String getTaskType();
    String getSource();
}