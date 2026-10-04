package com.B0cka.ege.repository;

import java.time.LocalDateTime;

public interface RecentTypeStatsProjection {
    String getTaskType();
    Double getRecentAccuracy();
    Long getAttemptCount();
    Long getDistinctTaskCount();
    LocalDateTime getLastAttemptAt();
}