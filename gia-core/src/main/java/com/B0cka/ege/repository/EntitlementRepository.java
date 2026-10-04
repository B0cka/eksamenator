package com.B0cka.ege.repository;

import com.B0cka.ege.entity.EntitlementEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EntitlementRepository extends JpaRepository<EntitlementEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM EntitlementEntity e WHERE e.userExternalId = :uid")
    Optional<EntitlementEntity> findByUserExternalIdForUpdate(@Param("uid") String uid);

    Optional<EntitlementEntity> findByUserExternalId(String externalId);

    @Modifying
    @Query(value = """
        INSERT INTO entitlements (user_external_id, plan_code, expires_at, source_payment_id, created_at)
        VALUES (:uid, :planCode, :expiresAt, :paymentId, now())
        ON CONFLICT (user_external_id) DO UPDATE
            SET plan_code = :planCode,
                expires_at = :expiresAt,
                source_payment_id = :paymentId
        """, nativeQuery = true)
    int upsert(
            @Param("uid") String uid,
            @Param("planCode") String planCode,
            @Param("expiresAt") Instant expiresAt,
            @Param("paymentId") UUID paymentId
    );

    Optional<EntitlementEntity> findBySourcePaymentId(UUID sourcePaymentId);
}