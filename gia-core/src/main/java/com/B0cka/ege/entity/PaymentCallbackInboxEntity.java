package com.B0cka.ege.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_callback_inbox",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "payment_callback_inbox_payment_event_unique",
                        columnNames = {"payment_id", "event_type"}
                )
        })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentCallbackInboxEntity {

    @Id
    private UUID eventId;

    @Column(name = "payment_id", nullable = false)
    private UUID paymentId;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Column(name = "uid", nullable = false)
    private String uid;

    @Column(name = "plan_id", nullable = false)
    private Long planId;

    @Column(name = "plan_code", nullable = false)
    private String planCode;

    @Column(name = "duration_days", nullable = false)
    private Integer durationDays;

    @Column(name = "paid_at", nullable = false)
    private Instant paidAt;

    @Column(name = "payload_sha256", nullable = false)
    private byte[] payloadSha256;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @PrePersist
    void prePersist() {
        if (receivedAt == null) receivedAt = Instant.now();
    }
}