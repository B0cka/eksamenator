package com.B0cka.ege.service.paymentService.impl;

import com.B0cka.ege.dto.error.PaymentError;
import com.B0cka.ege.entity.PaymentCheckoutAttempt;
import com.B0cka.ege.ex.PaymentServiceException;
import com.B0cka.ege.repository.PaymentCheckoutAttemptRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class CheckoutAttempts {

    private final PaymentCheckoutAttemptRepository attemptRepository;

    @Transactional
    public PaymentCheckoutAttempt prepare(UUID uid, long planId, String publicIdempotencyKey) {
        Optional<PaymentCheckoutAttempt> existing = attemptRepository
                .findByUserExternalIdAndPublicIdempotencyKey(uid.toString(), publicIdempotencyKey);

        if (existing.isPresent()) {
            PaymentCheckoutAttempt attempt = existing.get();

            if (attempt.getPlanId() != planId) {
                throw new PaymentServiceException(
                        409,
                        new PaymentError(
                                "Idempotency key conflict: different plan_id",
                                attempt.getPaymentId()
                        )
                );
            }

            log.info("Reusing existing attempt {} for public key {}",
                    attempt.getId(), publicIdempotencyKey);
            return attempt;
        }

        PaymentCheckoutAttempt newAttempt = PaymentCheckoutAttempt.builder()
                .userExternalId(uid.toString())
                .planId(planId)
                .publicIdempotencyKey(publicIdempotencyKey)
                .serviceIdempotencyKey(UUID.randomUUID().toString())
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        attemptRepository.save(newAttempt);
        log.info("Created new attempt {} for public key {}",
                newAttempt.getId(), publicIdempotencyKey);

        return newAttempt;
    }

    @Transactional
    public void rememberPaymentId(UUID attemptId, UUID paymentId) {
        int updated = attemptRepository.updatePaymentId(attemptId, paymentId);
        if (updated == 0) {
            log.warn("Failed to update payment_id for attempt {}", attemptId);
        } else {
            log.info("Updated payment_id for attempt {} to {}", attemptId, paymentId);
        }
    }
}