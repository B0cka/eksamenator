package com.B0cka.ege.service.paymentService.impl;

import com.B0cka.ege.component.cache.EntitlementCache;
import com.B0cka.ege.entity.EntitlementEntity;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.enums.PaymentRoleEnum;
import com.B0cka.ege.repository.EntitlementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class EntitlementServiceImpl {

    private final EntitlementRepository repository;
    private final EntitlementCache cache;

    @Transactional
    public void grantPurchasedPlanLocked(
            UserEntity user,
            String planCode,
            int durationDays,
            UUID paymentId,
            Instant paidAt) {

        if (repository.findBySourcePaymentId(paymentId).isPresent()) {
            log.info("Payment {} already granted, skipping", paymentId);
            return;
        }

        Optional<EntitlementEntity> existing = repository
                .findByUserExternalIdForUpdate(user.getExternalId());

        Instant now = Instant.now();
        Instant startFrom;

        if (existing.isPresent() && existing.get().getExpiresAt().isAfter(now)) {
            startFrom = existing.get().getExpiresAt();
        } else {
            startFrom = paidAt.isAfter(now) ? paidAt : now;
        }

        Instant expiresAt = startFrom.plus(durationDays, ChronoUnit.DAYS);

        repository.upsert(
                user.getExternalId(),
                planCode,
                expiresAt,
                paymentId
        );

        String role = PaymentRoleEnum.ROLE_SWAGA_PAYMENT.name();

        cache.setPaymentRole(user.getExternalId(), role);

        log.info("Entitlement granted: user={}, plan={}, expires={}",
                user.getExternalId(), planCode, expiresAt);
    }
}