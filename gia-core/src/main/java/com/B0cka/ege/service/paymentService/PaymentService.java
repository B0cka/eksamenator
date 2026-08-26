package com.B0cka.ege.service.paymentService;

import com.B0cka.ege.dto.response.response.PaymentResponse;
import java.util.UUID;

public interface PaymentService {
    PaymentResponse createPayment(UUID uid, long planId, String publicIdempotencyKey);
    PaymentResponse getPayment (UUID uid, UUID paymentId);
    void requireOwnedPayment(UUID uid, UUID paymentId);
}