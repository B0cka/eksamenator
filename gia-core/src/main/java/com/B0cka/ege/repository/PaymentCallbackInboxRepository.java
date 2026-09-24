package com.B0cka.ege.repository;

import com.B0cka.ege.entity.PaymentCallbackInboxEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentCallbackInboxRepository
        extends JpaRepository<PaymentCallbackInboxEntity, UUID> {

    @Modifying
    @Query(value = """
        INSERT INTO payment_callback_inbox
            (event_id, payment_id, event_type, uid, plan_id,
             plan_code, duration_days, paid_at, payload_sha256, received_at)
        VALUES (:eventId, :paymentId, :eventType, :uid, :planId,
                :planCode, :durationDays, :paidAt, :payloadSha256, now())
        ON CONFLICT (event_id) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(
            @Param("eventId") UUID eventId,
            @Param("paymentId") UUID paymentId,
            @Param("eventType") String eventType,
            @Param("uid") String uid,
            @Param("planId") Long planId,
            @Param("planCode") String planCode,
            @Param("durationDays") Integer durationDays,
            @Param("paidAt") Instant paidAt,
            @Param("payloadSha256") byte[] payloadSha256
    );

    Optional<PaymentCallbackInboxEntity> findByEventId(UUID eventId);

    Optional<PaymentCallbackInboxEntity> findByPaymentIdAndEventType(
            UUID paymentId, String eventType);

    List<PaymentCallbackInboxEntity> findByEventTypeAndPaymentIdIn(
            String eventType, java.util.Collection<UUID> paymentIds);

}