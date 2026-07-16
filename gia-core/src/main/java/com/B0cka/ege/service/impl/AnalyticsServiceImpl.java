package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.TaskTypeRegistry;
import com.B0cka.ege.dto.response.TaskDtoForStats;
import com.B0cka.ege.repository.AnalyticsRepository;
import com.B0cka.ege.repository.WeaknessStatsProjection;
import com.B0cka.ege.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnalyticsServiceImpl implements AnalyticsService {

    private final AnalyticsRepository analyticsRepository;
    private final TaskTypeRegistry taskTypeRegistry;

    @Override
    @Cacheable(value = "weaknessStats", key = "#root.target.getCurrentUserId()")
    public List<TaskDtoForStats> getStatsOfWeakness(Long grade, String subject) {
        String userId = getCurrentUserId();

        List<WeaknessStatsProjection> stats = analyticsRepository.findWeaknessStats(userId, grade, subject);

        return stats.stream()
                .map(s -> TaskDtoForStats.builder()
                        .type(s.getTaskType())
                        .grade(s.getGrade())
                        .subjectTag(s.getSubject())
                        .wording(taskTypeRegistry.getDescription(
                                s.getGrade(), s.getSubject(), s.getTaskType()
                        ))
                        .totalAttempts(s.getTotalAttempts())
                        .correctCount(s.getCorrectCount())
                        .successRate(calculateSuccessRate(s.getCorrectCount(), s.getTotalAttempts()))
                        .build())
                .toList();
    }
    private Float calculateSuccessRate(Long correctCount, Long totalAttempts) {
        if (totalAttempts == null || totalAttempts == 0) return 0f;
        if (correctCount == null) return 0f;
        return (correctCount.floatValue() / totalAttempts.floatValue()) * 100f;
    }

    private String getCurrentUserId() {
        return (String) SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getPrincipal();
    }
}