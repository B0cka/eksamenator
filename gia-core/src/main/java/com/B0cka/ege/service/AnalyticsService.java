package com.B0cka.ege.service;

import com.B0cka.ege.dto.response.TaskDtoForStats;

import java.util.List;

public interface AnalyticsService {
    List<TaskDtoForStats> getStatsOfWeakness(Long grade, String subject);
}