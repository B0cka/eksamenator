package service;

import com.B0cka.ege.entity.PaymentCheckoutAttempt;
import com.B0cka.ege.ex.PaymentServiceException;
import com.B0cka.ege.repository.PaymentCheckoutAttemptRepository;
import com.B0cka.ege.service.paymentService.impl.CheckoutAttempts;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("CheckoutAttempts: логика идемпотентности")
class CheckoutAttemptsTest {

    @Mock
    private PaymentCheckoutAttemptRepository attemptRepository;

    @InjectMocks
    private CheckoutAttempts checkoutAttempts;

    @Test
    @DisplayName("prepare: создаёт новую попытку если такой нет")
    void prepare_happy_path_test() {

        UUID uid = UUID.randomUUID();
        long planId = 1L;
        String publicKey = "puuuuuublic-swaga-key";

        when(attemptRepository.findByUserExternalIdAndPublicIdempotencyKey(
                uid.toString(), publicKey))
                .thenReturn(Optional.empty());

        when(attemptRepository.save(any(PaymentCheckoutAttempt.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        checkoutAttempts.prepare(uid, planId, publicKey);

        ArgumentCaptor<PaymentCheckoutAttempt> trap =
                ArgumentCaptor.forClass(PaymentCheckoutAttempt.class);
        verify(attemptRepository).save(trap.capture());
        PaymentCheckoutAttempt captured = trap.getValue();

        assertThat(captured.getUserExternalId()).isEqualTo(uid.toString());
        assertThat(captured.getPlanId()).isEqualTo(planId);
        assertThat(captured.getPublicIdempotencyKey()).isEqualTo(publicKey);
        assertThat(captured.getServiceIdempotencyKey()).isNotBlank();
        assertThat(captured.getPaymentId()).isNull();
    }


    @Test
    @DisplayName("prepare: возвращает уже существующую попытку")
    void get_old_attempt_happy_path_test() {

        UUID uid = UUID.randomUUID();
        long planId = 1L;
        String publicKey = "puuuuuublic-swaga-key";

        PaymentCheckoutAttempt old = PaymentCheckoutAttempt.builder()
                .userExternalId(uid.toString())
                .planId(planId)
                .publicIdempotencyKey(publicKey)
                .serviceIdempotencyKey(UUID.randomUUID().toString())
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();


        when(attemptRepository.findByUserExternalIdAndPublicIdempotencyKey(
                uid.toString(), publicKey))
                .thenReturn(Optional.ofNullable(old));

        PaymentCheckoutAttempt newAttempt = checkoutAttempts.prepare(uid, planId, publicKey);

        verify(attemptRepository, never()).save(any(PaymentCheckoutAttempt.class));

        assertThat(newAttempt.getUserExternalId()).isEqualTo(uid.toString());
        assertThat(newAttempt.getPlanId()).isEqualTo(planId);
        assertThat(newAttempt.getPublicIdempotencyKey()).isEqualTo(publicKey);
        assertThat(newAttempt.getServiceIdempotencyKey()).isNotBlank();
        assertThat(newAttempt.getPaymentId()).isNull();

    }

    @Test
    @DisplayName("prepare: выбрасывает ошибку при разных планах")
    void get_old_attempt_non_happy_path_test() {

        UUID uid = UUID.randomUUID();
        long planId = 1L;
        long otherPlanId = 2L;
        String publicKey = "puuuuuublic-swaga-key";

        PaymentCheckoutAttempt old = PaymentCheckoutAttempt.builder()
                .userExternalId(uid.toString())
                .planId(otherPlanId)
                .publicIdempotencyKey(publicKey)
                .serviceIdempotencyKey(UUID.randomUUID().toString())
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();


        when(attemptRepository.findByUserExternalIdAndPublicIdempotencyKey(
                uid.toString(), publicKey))
                .thenReturn(Optional.of(old));

        verify(attemptRepository, never()).save(any(PaymentCheckoutAttempt.class));

        assertThatThrownBy(() -> checkoutAttempts.prepare(uid, planId, publicKey))
                .isInstanceOf(PaymentServiceException.class)
                .hasMessageContaining("payment-service returned HTTP 409: Idempotency key conflict: different plan_id");

    }

}