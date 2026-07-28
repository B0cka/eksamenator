package com.B0cka.ege.repository;

public interface WeaknessStatsProjection {
    String getTaskType();
    Long getGrade();
    String getSubject();
    String getFormulation();
    Long getTotalAttempts();
    Long getCorrectCount();
}