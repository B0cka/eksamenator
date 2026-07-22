package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.TaskTypeRegistry;
import com.B0cka.ege.dto.request.ActivityAnal;
import com.B0cka.ege.dto.response.analytics.ForgettingDto;
import com.B0cka.ege.dto.response.analytics.ProgressDto;
import com.B0cka.ege.dto.response.analytics.TaskDtoForAnal;
import com.B0cka.ege.enums.ActivityEnum;
import com.B0cka.ege.repository.ActivityAnalProjection;
import com.B0cka.ege.repository.AnalyticsRepository;
import com.B0cka.ege.repository.ForgettingStatsProjection;
import com.B0cka.ege.repository.WeaknessStatsProjection;
import com.B0cka.ege.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnalyticsServiceImpl implements AnalyticsService {

    private final AnalyticsRepository analyticsRepository;
    private final TaskTypeRegistry taskTypeRegistry;

    @Value("${count.for.through.days}")
    private Long COUNT_FOR_THROUGH_DAYS;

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

    @Override
    public ProgressDto progressDto(Long grade, String subject) {

        String userId = getCurrentUserId();

        Long allSolvedTasks = analyticsRepository.allSolvedTasks(userId, grade, subject);
        Long allSolvedTasksTh = analyticsRepository.allSolvedTasksByTime(userId, grade, subject, COUNT_FOR_THROUGH_DAYS);

        List<ActivityAnalProjection> activity = analyticsRepository.activityUser(userId, grade, subject, COUNT_FOR_THROUGH_DAYS);

        Map<LocalDateTime, ActivityEnum> activityEnumMap = activity.stream()
                .map(a ->
                    ActivityAnal.builder()
                            .getSolvedTime(a.getSolvedTime())
                            .activityEnum(correctActivity(a.getTotalAttempts()))
                            .build()
                    ).collect(Collectors.toMap(ActivityAnal::getGetSolvedTime, ActivityAnal::getActivityEnum));


    }

    private Float calculateSuccessRate(Long correctCount, Long totalAttempts) {
        if (totalAttempts == null || totalAttempts == 0) return 0f;
        if (correctCount == null) return 0f;
        float rate = (correctCount.floatValue() / totalAttempts.floatValue()) * 100f;
        return Math.round(rate * 100f) / 100f;
    }

    private ActivityEnum correctActivity(Long count){

        if (count >= 50){
            return ActivityEnum.SUPERNOVA;
        } else if (count >= 25) {
            return ActivityEnum.HOT;
        } else if (count >= 5) {
            return ActivityEnum.WARM;
        } else{
            return ActivityEnum.COLD;
        }
    }

    private String getCurrentUserId() {
        return (String) SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getPrincipal();
    }
}