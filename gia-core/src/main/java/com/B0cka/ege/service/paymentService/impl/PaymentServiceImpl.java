// service/paymentService/impl/PaymentServiceImpl.java
package com.B0cka.ege.service.paymentService.impl;

import com.B0cka.ege.dto.response.response.PaymentResponse;
import com.B0cka.ege.entity.PaymentCheckoutAttempt;
import com.B0cka.ege.ex.PaymentServiceException;
import com.B0cka.ege.repository.PaymentCheckoutAttemptRepository;
import com.B0cka.ege.service.client.PaymentServiceClient;
import com.B0cka.ege.service.paymentService.PaymentService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {

    private final PaymentCheckoutAttemptRepository attemptRepository;
    private final PaymentServiceClient paymentClient;

    @Override
    public PaymentResponse createPayment(UUID uid, long planId, String publicIdempotencyKey) {
        String requestId = UUID.randomUUID().toString();

        PaymentCheckoutAttempt attempt = prepareAttempt(uid, planId, publicIdempotencyKey);

        try {

            log.info("Calling payment service for attempt {}", attempt.getId());
            PaymentResponse response = paymentClient.createPayment(
                    uid,
                    planId,
                    attempt.getServiceIdempotencyKey(),
                    requestId
            );

            rememberPaymentId(attempt.getId(), response.id());

            return response;

        } catch (PaymentServiceException failure) {
            // Если Go-сервис вернул payment_id в ошибке, сохраняем его для диагностики
            if (failure.paymentId() != null) {
                rememberPaymentId(attempt.getId(), failure.paymentId());
            }
            throw failure;
        }
    }

    /**
     * Подготавливает attempt в транзакции.
     * Проверяет, существует ли уже attempt с таким публичным ключом.
     * Если да - проверяет, что plan_id совпадает (иначе 409).
     * Если нет - создает новый attempt со сгенерированным внутренним ключом.
     */
    @Transactional
    public PaymentCheckoutAttempt prepareAttempt(UUID uid, long planId, String publicIdempotencyKey) {
        Optional<PaymentCheckoutAttempt> existing = attemptRepository
                .findByUserExternalIdAndPublicIdempotencyKey(uid.toString(), publicIdempotencyKey);

        if (existing.isPresent()) {
            PaymentCheckoutAttempt attempt = existing.get();

            if (attempt.getPlanId() != planId) {
                throw new PaymentServiceException(
                        409,
                        new com.B0cka.ege.dto.error.PaymentError(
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