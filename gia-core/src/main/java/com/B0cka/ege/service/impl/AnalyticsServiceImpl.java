package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.TaskTypeRegistry;
import com.B0cka.ege.dto.response.analytics.ForgettingDto;
import com.B0cka.ege.dto.response.analytics.TaskDtoForAnal;
import com.B0cka.ege.repository.AnalyticsRepository;
import com.B0cka.ege.repository.ForgettingStatsProjection;
import com.B0cka.ege.repository.WeaknessStatsProjection;
import com.B0cka.ege.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnalyticsServiceImpl implements AnalyticsService {

    private final AnalyticsRepository analyticsRepository;
    private final TaskTypeRegistry taskTypeRegistry;

    @Override
    @Cacheable(value = "weaknessStats", key = "T(com.B0cka.ege.service.impl.AnalyticsServiceImpl).getCurrentUserIdStatic()")
    public List<TaskDtoForAnal> getStatsOfWeakness(Long grade, String subject) {
        String userId = getCurrentUserId();

        List<WeaknessStatsProjection> stats = analyticsRepository.findWeaknessStats(userId, grade, subject);

        return stats.stream()
                .map(s -> TaskDtoForAnal.builder()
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

    @Override
    public List<ForgettingDto> getForgettingTopics(Long grade, String subject) {

        String userId = getCurrentUserId();

        List<ForgettingStatsProjection> stats = analyticsRepository.findForgettingStats(userId, grade, subject);

        return stats.stream()
                .map(s -> {
                    int daysSince = (int) java.time.Duration.between(s.getLastSolvedAt(), LocalDateTime.now()).toDays();
                    float baseAcc = s.getTotalAttempts() > 0
                            ? (float) s.getCorrectCount() / s.getTotalAttempts()
                            : 0f;
                    double decayFactor = Math.pow(0.95, daysSince / 7.0);
                    float expectedAcc = (float) (baseAcc * decayFactor);
                    return ForgettingDto.builder()
                            .grade(s.getGrade())
                            .subjectTag(s.getSubject())
                            .type(s.getTaskType())
                            .wording(taskTypeRegistry.getDescription(s.getGrade(), s.getSubject(), s.getTaskType()))
                            .daysSinceLastPractice(daysSince)
                            .baseAccuracy(baseAcc)
                            .expectedAccuracy(expectedAcc)
                            .build();
                }).toList();


    }

    private Float calculateSuccessRate(Long correctCount, Long totalAttempts) {
        if (totalAttempts == null || totalAttempts == 0) return 0f;
        if (correctCount == null) return 0f;
        float rate = (correctCount.floatValue() / totalAttempts.floatValue()) * 100f;
        return Math.round(rate * 100f) / 100f;
    }

    private String getCurrentUserId() {
        return (String) SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getPrincipal();
    }
}