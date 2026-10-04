package com.B0cka.ege.service.paymentService.impl;

import com.B0cka.ege.dto.response.response.PaymentResponse;
import com.B0cka.ege.entity.PaymentCheckoutAttempt;
import com.B0cka.ege.ex.PaymentServiceException;
import com.B0cka.ege.repository.PaymentCheckoutAttemptRepository;
import com.B0cka.ege.service.client.PaymentServiceClient;
import com.B0cka.ege.service.paymentService.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {

    private final CheckoutAttempts checkoutAttempts;
    private final PaymentServiceClient paymentClient;
    private final PaymentCheckoutAttemptRepository attemptRepository;

    @Override
    public PaymentResponse createPayment(UUID uid, long planId, String publicIdempotencyKey) {
        String requestId = UUID.randomUUID().toString();

        PaymentCheckoutAttempt attempt = checkoutAttempts.prepare(uid, planId, publicIdempotencyKey);

        try {

            if (attempt.getPaymentId() != null) {
                return paymentClient.getPayment(attempt.getPaymentId(), UUID.randomUUID().toString());
            }

            PaymentResponse response = paymentClient.createPayment(
                    uid,
                    planId,
                    attempt.getServiceIdempotencyKey(),
                    requestId
            );

            checkoutAttempts.rememberPaymentId(attempt.getId(), response.id());
            return response;

        } catch (PaymentServiceException failure) {
            if (failure.paymentId() != null) {
                checkoutAttempts.rememberPaymentId(attempt.getId(), failure.paymentId());
            }
            throw failure;
        }
    }

    @Override
    public PaymentResponse getPayment(UUID uid, UUID paymentId) {
        requireOwnedPayment(uid, paymentId);
        String requestId = UUID.randomUUID().toString();
        return paymentClient.getPayment(paymentId, requestId);
    }

    @Override
    public void requireOwnedPayment(UUID uid, UUID paymentId) {
        Optional<PaymentCheckoutAttempt> attempt = attemptRepository
                .findByUserExternalIdAndPaymentId(uid.toString(), paymentId);

        if (attempt.isEmpty()) {
            throw new PaymentServiceException(
                    404,
                    new com.B0cka.ege.dto.error.PaymentError(
                            "Payment not found or does not belong to user",
                            paymentId
                    )
            );
        }
    }
}