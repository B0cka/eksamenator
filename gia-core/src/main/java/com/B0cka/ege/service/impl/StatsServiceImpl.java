package com.B0cka.ege.service.impl;

import com.B0cka.ege.config.FlowProperties;
import com.B0cka.ege.dto.response.FlowFunnelStatsDto;
import com.B0cka.ege.repository.PaymentCallbackInboxRepository;
import com.B0cka.ege.service.flow.FlowPolicy;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StatsServiceImpl implements StatsService {

    private final AppEventRepository appEventRepository;
    private final PaymentCallbackInboxRepository paymentInbox;
    private final ObjectMapper objectMapper;
    private final FlowProperties flowProperties;
    private final Clock flowClock;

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

    @Override
    public void trackFlow(AppEventType eventType, Long grade, String subject, UUID paymentId, Instant occurredAt) {
        String userId = getCurrentUserIdSafe();
        var productDate = occurredAt.atZone(flowProperties.getProductZone()).toLocalDate();

        if (eventType == AppEventType.FLOW_STARTED || eventType == AppEventType.FLOW_LIMIT_REACHED) {
            LocalDateTime from = LocalDateTime.ofInstant(
                    productDate.atStartOfDay(flowProperties.getProductZone()).toInstant(), flowClock.getZone());
            LocalDateTime to = LocalDateTime.ofInstant(
                    productDate.plusDays(1).atStartOfDay(flowProperties.getProductZone()).toInstant(), flowClock.getZone());
            if (appEventRepository.existsByUserIdAndEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                    userId, eventType.name(), from, to)) return;
        }

        Map<String, String> properties = new HashMap<>();
        properties.put("productDate", productDate.toString());
        properties.put("algorithmVersion", FlowPolicy.ALGORITHM_VERSION);
        if (paymentId != null) properties.put("paymentId", paymentId.toString());

        try {
            appEventRepository.save(AppEventEntity.builder().eventType(eventType.name()).userId(userId)
                    .grade(grade).subject(subject).createdAt(LocalDateTime.ofInstant(occurredAt, flowClock.getZone()))
                    .properties(objectMapper.writeValueAsString(properties)).build());
        } catch (JsonProcessingException failure) {
            throw new IllegalStateException("Cannot serialize Flow event properties", failure);
        }
    }

    @Override
    public FlowFunnelStatsDto getFlowStats(Long grade, String subject, Integer hours) {
        int safeHours = (hours == null || hours <= 0) ? 24 : hours;
        LocalDateTime to = LocalDateTime.ofInstant(flowClock.instant(), flowClock.getZone());
        LocalDateTime from = to.minusHours(safeHours);

        List<AppEventEntity> events = appEventRepository.findEvents(from, grade, subject).stream()
                .filter(event -> !event.getCreatedAt().isAfter(to)).toList();

        Set<UUID> paymentIds = events.stream()
                .filter(event -> AppEventType.FLOW_CHECKOUT_OPENED.name().equals(event.getEventType())
                        || AppEventType.FLOW_PRO_TASK_ISSUED.name().equals(event.getEventType()))
                .map(this::paymentId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<UUID, String> confirmedOwners = new HashMap<>();
        if (!paymentIds.isEmpty()) {
            paymentInbox.findByEventTypeAndPaymentIdIn("payment.succeeded", paymentIds)
                    .forEach(payment -> confirmedOwners.put(payment.getPaymentId(), payment.getUid()));
        }

        return new FlowFunnelStatsDto(from, to, grade, subject,
                users(events, AppEventType.FLOW_STARTED), users(events, AppEventType.FLOW_LIMIT_REACHED),
                users(events, AppEventType.FLOW_CONTINUE_CLICKED), users(events, AppEventType.FLOW_CHECKOUT_OPENED),
                paidUsers(events, AppEventType.FLOW_CHECKOUT_OPENED, confirmedOwners),
                paidUsers(events, AppEventType.FLOW_PRO_TASK_ISSUED, confirmedOwners));
    }

    private long users(List<AppEventEntity> events, AppEventType type) {
        return events.stream().filter(event -> type.name().equals(event.getEventType()))
                .map(AppEventEntity::getUserId).filter(Objects::nonNull).distinct().count();
    }

    private long paidUsers(List<AppEventEntity> events, AppEventType type, Map<UUID, String> owners) {
        return events.stream().filter(event -> type.name().equals(event.getEventType()))
                .filter(event -> event.getUserId() != null && event.getUserId().equals(owners.get(paymentId(event))))
                .map(AppEventEntity::getUserId).distinct().count();
    }

    private UUID paymentId(AppEventEntity event) {
        if (event.getProperties() == null) return null;
        try {
            String id = objectMapper.readTree(event.getProperties()).path("paymentId").asText(null);
            return id == null ? null : UUID.fromString(id);
        } catch (JsonProcessingException | IllegalArgumentException invalidProperties) {
            return null;
        }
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