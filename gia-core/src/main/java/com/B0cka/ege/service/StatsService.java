package com.B0cka.ege.service;

import com.B0cka.ege.dto.response.EventStatsDto;
import com.B0cka.ege.enums.AppEventType;

public interface StatsService {
    void track(AppEventType eventType, Long grade, String subject);
    EventStatsDto getStats(Long grade, String subject, Integer hours);
    void trackFlow(AppEventType eventType, Long grade, String subject,
                   java.util.UUID paymentId, java.time.Instant occurredAt);
    com.B0cka.ege.dto.response.FlowFunnelStatsDto getFlowStats(Long grade, String subject, Integer hours);
}