package com.B0cka.ege.controller;

import com.B0cka.ege.dto.request.FlowClientEventRequest;
import com.B0cka.ege.dto.response.FlowFunnelStatsDto;
import com.B0cka.ege.enums.AppEventType;
import com.B0cka.ege.service.paymentService.PaymentService;
import java.time.Clock;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.server.ResponseStatusException;
import com.B0cka.ege.dto.response.EventStatsDto;
import com.B0cka.ege.service.StatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/stats")
@RequiredArgsConstructor
public class StatsController {

    private final StatsService statsService;
    private final PaymentService paymentService;
    private final Clock flowClock;

    @PreAuthorize("hasRole('USER') or hasRole('CONUSER') or hasRole('GOD_MODE')")
    @PostMapping("/flow")
    public ResponseEntity<Void> trackFlowClientEvent(@RequestBody FlowClientEventRequest request,
                                                     Authentication authentication) {
        if (request.grade() == null || (request.grade() != 9L && request.grade() != 11L)
                || request.subject() == null || request.subject().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "grade and subject are required");
        }

        AppEventType type;
        if ("FLOW_CONTINUE_CLICKED".equals(request.eventType()) && request.paymentId() == null) {
            type = AppEventType.FLOW_CONTINUE_CLICKED;
        } else if ("FLOW_CHECKOUT_OPENED".equals(request.eventType()) && request.paymentId() != null) {
            type = AppEventType.FLOW_CHECKOUT_OPENED;
            paymentService.requireOwnedPayment(UUID.fromString((String) authentication.getPrincipal()), request.paymentId());
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported Flow client event or paymentId");
        }

        statsService.trackFlow(type, request.grade(), request.subject(), request.paymentId(), flowClock.instant());
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasRole('GOD_MODE')")
    @GetMapping("/flow")
    public FlowFunnelStatsDto getFlowStats(@RequestParam(required = false) Long grade,
                                           @RequestParam(required = false) String subject,
                                           @RequestParam(defaultValue = "24") Integer hours) {
        return statsService.getFlowStats(grade, subject, hours);
    }

    @PreAuthorize("hasRole('GOD_MODE')")
    @GetMapping
    public EventStatsDto getStats(
            @RequestParam(required = false) Long grade,
            @RequestParam(required = false) String subject,
            @RequestParam(defaultValue = "24") Integer hours
    ) {
        return statsService.getStats(grade, subject, hours);
    }
}