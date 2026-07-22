package com.B0cka.ege.service;

import com.B0cka.ege.dto.response.analytics.ForgettingDto;
import com.B0cka.ege.dto.response.analytics.ProgressDto;
import com.B0cka.ege.dto.response.analytics.TaskDtoForAnal;

import java.util.List;

public interface AnalyticsService {
    List<TaskDtoForAnal> getStatsOfWeakness(Long grade, String subject);

    List<ForgettingDto> getForgettingTopics(Long grade, String subject);

    ProgressDto progressDto(Long grade, String subject);
}