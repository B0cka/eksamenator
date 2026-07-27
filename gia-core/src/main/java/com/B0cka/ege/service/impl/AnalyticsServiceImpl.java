package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.TaskTypeRegistry;
import com.B0cka.ege.dto.request.ActivityAnal;
import com.B0cka.ege.dto.response.analytics.*;
import com.B0cka.ege.enums.ActivityEnum;
import com.B0cka.ege.enums.MasteryStatusEnum;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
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
                }).sorted(Comparator.comparing(ForgettingDto::getDaysSinceLastPractice)).toList().reversed();



    }

    @Override
    public ProgressDto progressDto(Long grade, String subject) {
        String userId = getCurrentUserId();

        return ProgressDto.builder()
                .activityMap(getActivityEnumMap(userId, grade, subject, COUNT_FOR_THROUGH_DAYS))
                .allSolvedTasks(getAllSolvedTasks(userId, grade, subject))
                .solvedLastNDays(getAllSolvedTasksByTime(userId, grade, subject, COUNT_FOR_THROUGH_DAYS))
                .currentStreak(getCurrentStreak(userId, grade, subject, COUNT_FOR_THROUGH_DAYS))
                .masteringDto(getMastering(userId, grade, subject))
                .build();
    }

    private Map<LocalDate, ActivityEnum> getActivityEnumMap(String userId, Long grade, String subject, Long time) {

        return analyticsRepository.activityUser(userId, grade, subject, time)
                .stream()
                .map(a ->
                        ActivityAnal.builder()
                                .solvedTime(a.getSolvedTime())
                                .activityEnum(correctActivity(a.getTotalAttempts()))
                                .build()
                ).collect(Collectors.toMap(ActivityAnal::getSolvedTime, ActivityAnal::getActivityEnum));

    }

    private Long getAllSolvedTasks(String userId, Long grade, String subject){
        return analyticsRepository.allSolvedTasks(userId, grade, subject);
    }

    private Long getAllSolvedTasksByTime(String userId, Long grade, String subject, Long time){
        return analyticsRepository.allSolvedTasksByTime(userId, grade, subject, time);
    }

    private Long getCurrentStreak(String userId, Long grade, String subject, Long time){

        List<LocalDate> dates = analyticsRepository.activityUser(userId, grade, subject, COUNT_FOR_THROUGH_DAYS)
    .stream()
                .map(ActivityAnalProjection::getSolvedTime)
                .toList();

        LocalDate today = LocalDate.now();
        long streak = 0;
        while (dates.contains(today)) {
            streak++;
            today = today.minusDays(1);
        }

        return streak;
    }

    private MasteringDto getMastering(String userId, Long grade, String subject) {

        List<ForgettingStatsProjection> stats = analyticsRepository.findForgettingStats(userId, grade, subject);

        Map<String, String> masteryMap = stats.stream()
                .filter(s -> s.getCorrectCount() != null && s.getTotalAttempts() != null
                        && s.getTotalAttempts() > 0
                        && (double) s.getCorrectCount() / s.getTotalAttempts() >= 0.85)
                .collect(Collectors.toMap(
                        ForgettingStatsProjection::getTaskType,
                        s -> taskTypeRegistry.getDescription(grade, subject, s.getTaskType()),
                        (existing, replacement) -> existing
                ));

        return MasteringDto.builder()
                .allTasksCount(taskTypeRegistry.getTotalTaskCount(grade, subject))
                .masteringByType(masteryMap)
                .masteringTasksCount((long) masteryMap.size())
                .build();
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
        } else if (count >= 1) {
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