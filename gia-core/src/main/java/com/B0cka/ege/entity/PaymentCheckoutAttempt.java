package com.B0cka.ege.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "payment_checkout_attempt")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentCheckoutAttempt {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_external_id", nullable = false)
    private String userExternalId;

    @Column(name = "plan_id", nullable = false)
    private Long planId;

    @Column(name = "public_idempotency_key", nullable = false)
    private String publicIdempotencyKey;

    @Column(name = "service_idempotency_key", nullable = false)
    private String serviceIdempotencyKey;

    @Column(name = "payment_id")
    private UUID paymentId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}