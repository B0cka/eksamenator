package com.B0cka.ege.repository;

public interface TaskTypeStatsProjection {
    String getType();
    Long getTotalCount();
    Long getSolvedCount();
    Long getUnsolvedCount();
}