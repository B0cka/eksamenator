package com.B0cka.ege.controller;

import com.B0cka.ege.dto.request.payment.PublicCreatePaymentRequest;
import com.B0cka.ege.dto.response.response.PaymentResponse;
import com.B0cka.ege.service.paymentService.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RequiredArgsConstructor
@RestController
@Slf4j
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/api/payments")
    public PaymentResponse create(
            Authentication authentication,
            @RequestHeader("Idempotency-Key") String publicIdempotencyKey,
            @Valid @RequestBody PublicCreatePaymentRequest request
    ) {

        return paymentService.createPayment(
                UUID.fromString((String) authentication.getPrincipal()),
                request.planId(),
                publicIdempotencyKey);

    }

    @GetMapping("/api/payments/{paymentId}")
    public PaymentResponse get(
            Authentication authentication,
            @PathVariable UUID paymentId
    ) {

        return paymentService.getPayment(
                UUID.fromString((String) authentication.getPrincipal()),
                paymentId
        );

    }


}
