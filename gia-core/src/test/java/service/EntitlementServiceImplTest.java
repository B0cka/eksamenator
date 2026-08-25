package service;

import com.B0cka.ege.component.cache.EntitlementCache;
import com.B0cka.ege.entity.EntitlementEntity;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.enums.PaymentRoleEnum;
import com.B0cka.ege.repository.EntitlementRepository;
import com.B0cka.ege.service.paymentService.impl.EntitlementServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("EntitlementServiceImpl тесты")
class EntitlementServiceImplTest {

    @Mock
    private EntitlementRepository repository;

    @Mock
    private EntitlementCache cache;

    @InjectMocks
    private EntitlementServiceImpl entitlementService;

    private UserEntity user;
    private UUID paymentId;

    @BeforeEach
    void setUp() {
        user = UserEntity.builder()
                .externalId("user-ext-123")
                .username("testuser")
                .build();
        paymentId = UUID.randomUUID();
    }

    // ============= Идемпотентность =============

    @Test
    @DisplayName("Платёж уже выдан -> skip, без upsert и кэша")
    void alreadyGranted_skips() {
        EntitlementEntity already = EntitlementEntity.builder()
                .userExternalId(user.getExternalId())
                .planCode("pro_month")
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                .sourcePaymentId(paymentId)
                .build();

        when(repository.findBySourcePaymentId(paymentId)).thenReturn(Optional.of(already));

        entitlementService.grantPurchasedPlanLocked(user, "pro_month", 30, paymentId, Instant.now());

        verify(repository).findBySourcePaymentId(paymentId);
        verify(repository, never()).findByUserExternalIdForUpdate(anyString());
        verify(repository, never()).upsert(anyString(), anyString(), any(Instant.class), any(UUID.class));
        verify(cache, never()).setPaymentRole(anyString(), anyString());
    }

    // ============= Новый пользователь =============

    @Test
    @DisplayName("Нет подписки, paidAt в прошлом -> старт от now")
    void newUser_paidAtInPast_startsFromNow() {
        when(repository.findBySourcePaymentId(paymentId)).thenReturn(Optional.empty());
        when(repository.findByUserExternalIdForUpdate(user.getExternalId())).thenReturn(Optional.empty());

        Instant paidAt = Instant.now().minus(5, ChronoUnit.MINUTES);

        entitlementService.grantPurchasedPlanLocked(user, "pro_month", 30, paymentId, paidAt);

        assertCloseTo(captureExpiresAt(), Instant.now().plus(30, ChronoUnit.DAYS), 5);
        verify(cache).setPaymentRole(user.getExternalId(), PaymentRoleEnum.ROLE_SWAGA_PAYMENT.name());
    }

    @Test
    @DisplayName("Нет подписки, paidAt в будущем -> старт от paidAt")
    void newUser_paidAtInFuture_startsFromPaidAt() {
        when(repository.findBySourcePaymentId(paymentId)).thenReturn(Optional.empty());
        when(repository.findByUserExternalIdForUpdate(user.getExternalId())).thenReturn(Optional.empty());

        Instant paidAt = Instant.now().plus(2, ChronoUnit.HOURS);

        entitlementService.grantPurchasedPlanLocked(user, "pro_month", 30, paymentId, paidAt);

        assertCloseTo(captureExpiresAt(), paidAt.plus(30, ChronoUnit.DAYS), 5);
    }

    // ============= Активная подписка =============

    @Test
    @DisplayName("Активная подписка -> продление от текущего expiresAt")
    void activeSubscription_extendsFromExpiry() {
        Instant currentExpiry = Instant.now().plus(10, ChronoUnit.DAYS);
        EntitlementEntity existing = EntitlementEntity.builder()
                .userExternalId(user.getExternalId())
                .planCode("pro_month")
                .expiresAt(currentExpiry)
                .sourcePaymentId(UUID.randomUUID())
                .build();

        when(repository.findBySourcePaymentId(paymentId)).thenReturn(Optional.empty());
        when(repository.findByUserExternalIdForUpdate(user.getExternalId())).thenReturn(Optional.of(existing));

        entitlementService.grantPurchasedPlanLocked(user, "pro_month", 30, paymentId, Instant.now());

        // 10 оставшихся дней + 30 новых
        assertCloseTo(captureExpiresAt(), currentExpiry.plus(30, ChronoUnit.DAYS), 5);
    }

    // ============= Просроченная подписка =============

    @Test
    @DisplayName("Просрочена, paidAt в прошлом -> старт от now")
    void expiredSubscription_paidAtInPast_startsFromNow() {
        EntitlementEntity existing = EntitlementEntity.builder()
                .userExternalId(user.getExternalId())
                .planCode("pro_month")
                .expiresAt(Instant.now().minus(5, ChronoUnit.DAYS))
                .sourcePaymentId(UUID.randomUUID())
                .build();

        when(repository.findBySourcePaymentId(paymentId)).thenReturn(Optional.empty());
        when(repository.findByUserExternalIdForUpdate(user.getExternalId())).thenReturn(Optional.of(existing));

        Instant paidAt = Instant.now().minus(1, ChronoUnit.HOURS);

        entitlementService.grantPurchasedPlanLocked(user, "pro_month", 30, paymentId, paidAt);

        assertCloseTo(captureExpiresAt(), Instant.now().plus(30, ChronoUnit.DAYS), 5);
    }

    @Test
    @DisplayName("Просрочена, paidAt в будущем -> старт от paidAt")
    void expiredSubscription_paidAtInFuture_startsFromPaidAt() {
        EntitlementEntity existing = EntitlementEntity.builder()
                .userExternalId(user.getExternalId())
                .planCode("pro_month")
                .expiresAt(Instant.now().minus(5, ChronoUnit.DAYS))
                .sourcePaymentId(UUID.randomUUID())
                .build();

        when(repository.findBySourcePaymentId(paymentId)).thenReturn(Optional.empty());
        when(repository.findByUserExternalIdForUpdate(user.getExternalId())).thenReturn(Optional.of(existing));

        Instant paidAt = Instant.now().plus(3, ChronoUnit.HOURS);

        entitlementService.grantPurchasedPlanLocked(user, "pro_month", 30, paymentId, paidAt);

        assertCloseTo(captureExpiresAt(), paidAt.plus(30, ChronoUnit.DAYS), 5);
    }

    // ============= Роль и planCode =============

    @Test
    @DisplayName("В кэш всегда ROLE_SWAGA_PAYMENT, в БД уходит planCode")
    void roleIsAlwaysSwaga_dbGetsPlanCode() {
        when(repository.findBySourcePaymentId(paymentId)).thenReturn(Optional.empty());
        when(repository.findByUserExternalIdForUpdate(user.getExternalId())).thenReturn(Optional.empty());

        entitlementService.grantPurchasedPlanLocked(user, "premium_year", 365, paymentId, Instant.now());

        verify(repository).upsert(eq(user.getExternalId()), eq("premium_year"), any(Instant.class), eq(paymentId));
        verify(cache).setPaymentRole(user.getExternalId(), "ROLE_SWAGA_PAYMENT");
    }

    // ============= helpers =============

    private Instant captureExpiresAt() {
        ArgumentCaptor<Instant> captor = ArgumentCaptor.forClass(Instant.class);
        verify(repository).upsert(anyString(), anyString(), captor.capture(), any(UUID.class));
        return captor.getValue();
    }

    /** Простейшая проверка "примерно равно" без экзотики AssertJ */
    private void assertCloseTo(Instant actual, Instant expected, long toleranceSeconds) {
        long diffSeconds = Math.abs(Duration.between(expected, actual).getSeconds());
        assertThat(diffSeconds)
                .as("Ожидал %s, получил %s, разница %s сек", expected, actual, diffSeconds)
                .isLessThanOrEqualTo(toleranceSeconds);
    }
}