package service;

import com.B0cka.ege.dto.error.PaymentError;
import com.B0cka.ege.dto.response.response.PaymentResponse;
import com.B0cka.ege.entity.PaymentCheckoutAttempt;
import com.B0cka.ege.ex.PaymentServiceException;
import com.B0cka.ege.repository.PaymentCheckoutAttemptRepository;
import com.B0cka.ege.service.client.PaymentServiceClient;
import com.B0cka.ege.service.paymentService.impl.CheckoutAttempts;
import com.B0cka.ege.service.paymentService.impl.PaymentServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.URI;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("PaymentServiceImpl: логика создания попыток платежей")
public class PaymentServiceImplTest {

    @Mock
    private CheckoutAttempts checkoutAttempts;
    @Mock
    private PaymentServiceClient paymentClient;
    @Mock
    private PaymentCheckoutAttemptRepository attemptRepository;

    @InjectMocks
    private PaymentServiceImpl paymentService;

    @Test
    @DisplayName("Успешное создание платежа: вызывается клиент и сохраняется paymentId")
    void createPayment_success() {

        UUID uid = UUID.randomUUID();
        long planId = 1L;
        String publicKey = "public-key";
        String serviceKey = "service-key";
        UUID attemptId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();

        PaymentCheckoutAttempt attempt = PaymentCheckoutAttempt.builder()
                .id(attemptId)
                .serviceIdempotencyKey(serviceKey)
                .build();

        PaymentResponse expectedResponse = new PaymentResponse(
                paymentId,
                "pending",
                URI.create("https://yoomoney.ru/checkout/...")
        );

        when(checkoutAttempts.prepare(uid, planId, publicKey)).thenReturn(attempt);

        when(paymentClient.createPayment(eq(uid), eq(planId), eq(serviceKey), anyString()))
                .thenReturn(expectedResponse);

        PaymentResponse result = paymentService.createPayment(uid, planId, publicKey);

        assertThat(result).isEqualTo(expectedResponse);
        verify(checkoutAttempts).rememberPaymentId(attemptId, paymentId);
    }

    @Test
    @DisplayName("Ошибка с paymentId: paymentId сохраняется в attempt даже при исключении")
    void createPayment_errorWithPaymentId() {

        UUID uid = UUID.randomUUID();
        long planId = 1L;
        String publicKey = "public-key";
        String serviceKey = "service-key";
        UUID attemptId = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();

        PaymentCheckoutAttempt attempt = PaymentCheckoutAttempt.builder()
                .id(attemptId)
                .serviceIdempotencyKey(serviceKey)
                .build();

        PaymentServiceException exception = new PaymentServiceException(
                503,
                new PaymentError("payment provider result is temporarily unavailable", paymentId)
        );

        when(checkoutAttempts.prepare(uid, planId, publicKey)).thenReturn(attempt);
        when(paymentClient.createPayment(eq(uid), eq(planId), eq(serviceKey), anyString()))
                .thenThrow(exception);

        assertThatThrownBy(() -> paymentService.createPayment(uid, planId, publicKey))
                .isInstanceOf(PaymentServiceException.class)
                .matches(ex -> ((PaymentServiceException) ex).paymentId().equals(paymentId));

        verify(checkoutAttempts).rememberPaymentId(attemptId, paymentId);
    }

    @Test
    @DisplayName("Ошибка без paymentId: rememberPaymentId не вызывается")
    void createPayment_errorWithoutPaymentId() {

        UUID uid = UUID.randomUUID();
        long planId = 1L;
        String publicKey = "public-key";
        String serviceKey = "service-key";
        UUID attemptId = UUID.randomUUID();

        PaymentCheckoutAttempt attempt = PaymentCheckoutAttempt.builder()
                .id(attemptId)
                .serviceIdempotencyKey(serviceKey)
                .build();

        PaymentServiceException exception = new PaymentServiceException(
                400,
                new PaymentError("bad request", null)
        );

        when(checkoutAttempts.prepare(uid, planId, publicKey)).thenReturn(attempt);
        when(paymentClient.createPayment(eq(uid), eq(planId), eq(serviceKey), anyString()))
                .thenThrow(exception);

        assertThatThrownBy(() -> paymentService.createPayment(uid, planId, publicKey))
                .isInstanceOf(PaymentServiceException.class);

        verify(checkoutAttempts, never()).rememberPaymentId(any(), any());
    }
}