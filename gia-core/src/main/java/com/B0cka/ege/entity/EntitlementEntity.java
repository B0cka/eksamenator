package com.B0cka.ege.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "entitlements", uniqueConstraints = {
        @UniqueConstraint(name = "uq_entitlements_user", columnNames = "user_external_id")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EntitlementEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_external_id", nullable = false)
    private String userExternalId;

    @Column(name = "plan_code", nullable = false)
    private String planCode;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "source_payment_id", unique = true)
    private UUID sourcePaymentId;

    @Column(name = "created_at")
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = Instant.now();
    }
}