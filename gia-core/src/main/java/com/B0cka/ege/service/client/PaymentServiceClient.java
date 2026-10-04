package com.B0cka.ege.service.client;

import com.B0cka.ege.dto.error.PaymentError;
import com.B0cka.ege.dto.request.payment.CreatePaymentRequest;
import com.B0cka.ege.dto.response.response.PaymentResponse;
import com.B0cka.ege.ex.PaymentServiceException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public final class PaymentServiceClient {
    private static final int MAX_ERROR_BODY = 64 * 1024;

    private final RestClient paymentRestClient;
    private final ObjectMapper objectMapper;

    public PaymentResponse createPayment(
            UUID externalUserId,
            long planId,
            String idempotencyKey,
            String requestId
    ) {
        return requireBody(paymentRestClient.post()
                .uri("/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", idempotencyKey)
                .header("X-Request-ID", requestId)
                .body(new CreatePaymentRequest(externalUserId.toString(), planId))
                .retrieve()
                .onStatus(
                        status -> status.is3xxRedirection() || status.isError(),
                        this::handleError
                )
                .toEntity(PaymentResponse.class));
    }

    public PaymentResponse getPayment(UUID paymentId, String requestId) {
        return requireBody(paymentRestClient.get()
                .uri("/payments/{id}", paymentId)
                .header("X-Request-ID", requestId)
                .retrieve()
                .onStatus(
                        status -> status.is3xxRedirection() || status.isError(),
                        this::handleError
                )
                .toEntity(PaymentResponse.class));
    }


    private PaymentResponse requireBody(ResponseEntity<PaymentResponse> response) {
        if (response.getBody() == null) {
            throw new PaymentServiceException(
                    response.getStatusCode().value(),
                    new PaymentError("empty payment-service response", null)
            );
        }
        return response.getBody();
    }

    private void handleError(
            org.springframework.http.HttpRequest request,
            ClientHttpResponse response
    )
            throws IOException {
        byte[] bytes = response.getBody().readNBytes(MAX_ERROR_BODY + 1);
        if (bytes.length > MAX_ERROR_BODY) {
            throw new PaymentServiceException(
                    response.getStatusCode().value(),
                    new PaymentError("oversized payment-service error", null)
            );
        }

        PaymentError error;
        try {
            error = objectMapper.readValue(bytes, PaymentError.class);
        } catch (Exception ignored) {
            error = new PaymentError("invalid payment-service error", null);
        }
        throw new PaymentServiceException(response.getStatusCode().value(), error);
    }
}

