package com.B0cka.ege.dto.request;

import java.util.UUID;

/** Only the two client-observed Flow actions are accepted by StatsController. */
public record FlowClientEventRequest(String eventType, Long grade, String subject, UUID paymentId) {}