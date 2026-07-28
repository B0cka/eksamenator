package com.B0cka.ege.service.impl;

import com.B0cka.ege.dto.response.EventCountDto;
import com.B0cka.ege.dto.response.EventStatsDto;
import com.B0cka.ege.entity.AppEventEntity;
import com.B0cka.ege.enums.AppEventType;
import com.B0cka.ege.repository.AppEventRepository;
import com.B0cka.ege.service.StatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StatsServiceImpl implements StatsService {

    private final AppEventRepository appEventRepository;

    @Override
    public void track(AppEventType eventType, Long grade, String subject) {
        String userId = getCurrentUserIdSafe();

        appEventRepository.save(
                AppEventEntity.builder()
                        .eventType(eventType.name())
                        .userId(userId)
                        .grade(grade)
                        .subject(subject)
                        .createdAt(LocalDateTime.now())
                        .build()
        );
    }

    @Override
    public EventStatsDto getStats(Long grade, String subject, Integer hours) {
        int safeHours = (hours == null || hours <= 0) ? 24 : hours;
        LocalDateTime fromTime = LocalDateTime.now().minusHours(safeHours);

        List<AppEventEntity> events = appEventRepository.findEvents(fromTime, grade, subject);

        List<EventCountDto> counts = Arrays.stream(AppEventType.values())
                .map(type -> {
                    long count = events.stream()
                            .filter(e -> type.name().equals(e.getEventType()))
                            .count();

                    return EventCountDto.builder()
                            .eventType(type.name())
                            .count(count)
                            .build();
                })
                .toList();

        return EventStatsDto.builder()
                .fromTime(fromTime)
                .toTime(LocalDateTime.now())
                .grade(grade)
                .subject(subject)
                .events(counts)
                .build();
    }

    private String getCurrentUserIdSafe() {
        try {
            Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
            if (principal instanceof String s) {
                return s;
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}