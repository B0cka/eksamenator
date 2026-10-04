package com.B0cka.ege.dto.response;

import java.time.LocalDateTime;

/** Distinct users per step in the event window; payment facts come from the callback inbox. */
public record FlowFunnelStatsDto(
        LocalDateTime fromTime, LocalDateTime toTime, Long grade, String subject,
        long startedUsers, long limitReachedUsers, long continueClickedUsers, long checkoutOpenedUsers,
        long confirmedPaymentUsers, long paidFlowTaskUsers) {}