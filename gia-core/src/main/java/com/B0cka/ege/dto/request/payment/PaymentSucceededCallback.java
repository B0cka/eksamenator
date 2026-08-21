package com.B0cka.ege.dto.request.payment;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.UUID;

public record PaymentSucceededCallback(
        @JsonProperty("event_id") UUID eventId,
        String event,
        @JsonProperty("payment_id") UUID paymentId,
        UUID uid,
        @JsonProperty("plan_id") long planId,
        @JsonProperty("plan_code") String planCode,
        @JsonProperty("duration_days") int durationDays,
        @JsonProperty("paid_at") Instant paidAt
) {}