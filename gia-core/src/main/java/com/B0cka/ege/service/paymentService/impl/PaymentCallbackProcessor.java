package com.B0cka.ege.service.paymentService.impl;

import com.B0cka.ege.dto.request.payment.PaymentSucceededCallback;
import com.B0cka.ege.entity.PaymentCallbackInboxEntity;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.repository.PaymentCallbackInboxRepository;
import com.B0cka.ege.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentCallbackProcessor {

    private final PaymentCallbackInboxRepository inboxRepository;
    private final UserRepository userRepository;
    private final EntitlementServiceImpl entitlementService;

    @Transactional
    public void process(PaymentSucceededCallback event, byte[] rawBody) {
        byte[] payloadHash = sha256(rawBody);

        int inserted = inboxRepository.insertIfAbsent(
                event.eventId(),
                event.paymentId(),
                event.event(),
                event.uid().toString(),
                event.planId(),
                event.planCode(),
                event.durationDays(),
                event.paidAt(),
                payloadHash
        );

        if (inserted == 0) {
            var existing = inboxRepository
                    .findByEventId(event.eventId())
                    .or(() -> inboxRepository
                            .findByPaymentIdAndEventType(event.paymentId(), event.event()));

            if (existing.isPresent()) {
                byte[] existingHash = existing.get().getPayloadSha256();
                if (!MessageDigest.isEqual(existingHash, payloadHash)) {
                    log.error("SECURITY ALERT: callback collision! " +
                            "event_id={} but payload differs", event.eventId());
                    throw new IllegalStateException("Callback payload mismatch");
                }
                log.info("Duplicate callback event_id={}, skipping", event.eventId());
                return;
            }
            log.warn("Duplicate insert=0 but no record found, skipping");
            return;
        }

        UserEntity user = userRepository
                .findByExternalIdForUpdate(event.uid().toString())
                .orElseThrow(() -> new IllegalStateException(
                        "Signed callback references missing user: " + event.uid()));

        entitlementService.grantPurchasedPlanLocked(user,
                event.planCode(),
                event.durationDays(),
                event.paymentId(),
                event.paidAt());



    }

    private byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}