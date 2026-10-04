package com.B0cka.ege.controller;

import com.B0cka.ege.component.security.PaymentCallbackHmacFilter;
import com.B0cka.ege.dto.request.payment.PaymentSucceededCallback;
import com.B0cka.ege.service.paymentService.impl.PaymentCallbackProcessor;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.UUID;

@RestController
final class PaymentCallbackController {

    private final ObjectReader callbackReader;
    private final PaymentCallbackProcessor processor;

    PaymentCallbackController(ObjectMapper mapper, PaymentCallbackProcessor processor) {
        this.callbackReader = mapper.readerFor(PaymentSucceededCallback.class)
                .with(StreamReadFeature.STRICT_DUPLICATE_DETECTION.mappedFeature())
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        this.processor = processor;
    }

    @PostMapping(
            path = PaymentCallbackHmacFilter.PATH,
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    ResponseEntity<Void> accept(
            HttpServletRequest request,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @RequestHeader("X-Payment-Event-ID") UUID headerEventId
    ) {
        byte[] rawBody = (byte[]) request.getAttribute(
                PaymentCallbackHmacFilter.RAW_BODY_ATTRIBUTE);
        if (rawBody == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

        PaymentSucceededCallback event;
        try {
            event = callbackReader.readValue(rawBody);
        } catch (IOException invalidJson) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid callback JSON");
        }

        if (!"payment.succeeded".equals(event.event())
                || event.eventId() == null
                || !event.eventId().equals(idempotencyKey)
                || !event.eventId().equals(headerEventId)
                || event.paymentId() == null
                || event.uid() == null
                || event.planId() <= 0
                || event.planCode() == null || event.planCode().isBlank()
                || event.durationDays() <= 0
                || event.paidAt() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }

        processor.process(event, rawBody);
        return ResponseEntity.noContent().build();
    }
}