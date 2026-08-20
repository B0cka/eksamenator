// repository/PaymentCheckoutAttemptRepository.java
package com.B0cka.ege.repository;

import com.B0cka.ege.entity.PaymentCheckoutAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface PaymentCheckoutAttemptRepository extends JpaRepository<PaymentCheckoutAttempt, UUID> {

    Optional<PaymentCheckoutAttempt> findByUserExternalIdAndPublicIdempotencyKey(
            String userExternalId, String publicIdempotencyKey);

    Optional<PaymentCheckoutAttempt> findByUserExternalIdAndPaymentId(
            String userExternalId, UUID paymentId);

    @Modifying
    @Query("UPDATE PaymentCheckoutAttempt p SET p.paymentId = :paymentId, p.updatedAt = CURRENT_TIMESTAMP WHERE p.id = :attemptId")
    int updatePaymentId(@Param("attemptId") UUID attemptId, @Param("paymentId") UUID paymentId);
}