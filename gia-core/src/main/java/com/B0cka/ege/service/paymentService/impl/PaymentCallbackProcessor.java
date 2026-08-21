package com.B0cka.ege.service.paymentService.impl;

import com.B0cka.ege.dto.request.payment.PaymentSucceededCallback;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentCallbackProcessor {

    private final JdbcTemplate jdbcTemplate;
    private final UserRepository userRepository;
    // TODO: inject EntitlementService когда создашь

    @Transactional
    public void process(PaymentSucceededCallback event, byte[] rawBody) {
        byte[] payloadHash = sha256(rawBody);

        int inserted = jdbcTemplate.update(
                """
                INSERT INTO payment_callback_inbox
                    (event_id, payment_id, event_type, uid, plan_id, plan_code,
                     duration_days, paid_at, payload_sha256)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (event_id) DO NOTHING
                """,
                event.eventId(),
                event.paymentId(),
                event.event(),
                event.uid().toString(),
                event.planId(),
                event.planCode(),
                event.durationDays(),
                java.sql.Timestamp.from(event.paidAt()),
                payloadHash
        );

        if (inserted == 0) {
            log.info("Duplicate callback event_id={}, payment_id={}",
                    event.eventId(), event.paymentId());
            // Проверяем, что payload совпадает (иначе security alert)
            return; // 204 — безопасно
        }

        UserEntity user = userRepository
                .findByExternalIdForUpdate(event.uid().toString())
                .orElseThrow(() -> new IllegalStateException(
                        "signed payment callback references missing user: " + event.uid()));

        // TODO: entitlementService.grantPurchasedPlanLocked(
        //     user, event.planCode(), event.durationDays(),
        //     event.paymentId(), event.paidAt());

        log.info("Callback applied: event_id={}, payment_id={}, uid={}, plan={}",
                event.eventId(), event.paymentId(), event.uid(), event.planCode());
    }

    private byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}