package service;

import com.B0cka.ege.dto.request.payment.PaymentSucceededCallback;
import com.B0cka.ege.entity.PaymentCallbackInboxEntity;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.repository.PaymentCallbackInboxRepository;
import com.B0cka.ege.repository.UserRepository;
import com.B0cka.ege.service.paymentService.impl.EntitlementServiceImpl;
import com.B0cka.ege.service.paymentService.impl.PaymentCallbackProcessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("PaymentCallbackProcessor: inbox + entitlement")
class PaymentCallbackProcessorTest {

    @Mock private PaymentCallbackInboxRepository inboxRepository;
    @Mock private UserRepository userRepository;
    @Mock private EntitlementServiceImpl entitlementService;

    @InjectMocks
    private PaymentCallbackProcessor processor;

    private UUID eventId;
    private UUID paymentId;
    private UUID uid;
    private Instant paidAt;
    private PaymentSucceededCallback event;
    private byte[] rawBody;
    private UserEntity user;

    @BeforeEach
    void setUp() {
        eventId = UUID.randomUUID();
        paymentId = UUID.randomUUID();
        uid = UUID.randomUUID();
        paidAt = Instant.parse("2026-08-13T12:00:00Z");

        event = new PaymentSucceededCallback(
                eventId, "payment.succeeded", paymentId, uid,
                1L, "pro_month", 30, paidAt
        );
        rawBody = ("{\"event_id\":\"" + eventId + "\",\"event\":\"payment.succeeded\"}")
                .getBytes(StandardCharsets.UTF_8);
        user = UserEntity.builder()
                .externalId(uid.toString())
                .username("swaga")
                .build();
    }

    // ============= Happy path =============

    @Test
    @DisplayName("Новый event: inbox пишется с SHA-256(rawBody), entitlement выдаётся")
    void process_newEvent_writesInboxAndGrants() {
        when(inboxRepository.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(1);
        when(userRepository.findByExternalIdForUpdate(uid.toString()))
                .thenReturn(Optional.of(user));

        processor.process(event, rawBody);

        // 1. inbox записан с полями event и ПРАВИЛЬНЫМ хэшем
        ArgumentCaptor<byte[]> hashCaptor = ArgumentCaptor.forClass(byte[].class);
        verify(inboxRepository).insertIfAbsent(
                eq(eventId),
                eq(paymentId),
                eq("payment.succeeded"),
                eq(uid.toString()),
                eq(1L),
                eq("pro_month"),
                eq(30),
                eq(paidAt),
                hashCaptor.capture()
        );
        assertThat(hashCaptor.getValue()).isEqualTo(sha256(rawBody));

        // 2. юзер залочен (FOR UPDATE) и entitlement выдан с точными полями
        verify(userRepository).findByExternalIdForUpdate(uid.toString());
        verify(entitlementService).grantPurchasedPlanLocked(
                user, "pro_month", 30, paymentId, paidAt);

        // 3. dedupe-поиски при новом event не трогаем
        verify(inboxRepository, never()).findByEventId(any());
        verify(inboxRepository, never()).findByPaymentIdAndEventType(any(), any());
    }

    @Test
    @DisplayName("Новый event: порядок вызовов insert -> lock user -> grant")
    void process_newEvent_orderOfCalls() {
        when(inboxRepository.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(1);
        when(userRepository.findByExternalIdForUpdate(uid.toString()))
                .thenReturn(Optional.of(user));

        processor.process(event, rawBody);

        InOrder inOrder = inOrder(inboxRepository, userRepository, entitlementService);
        inOrder.verify(inboxRepository).insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any(), any());
        inOrder.verify(userRepository).findByExternalIdForUpdate(uid.toString());
        inOrder.verify(entitlementService).grantPurchasedPlanLocked(any(), any(), anyInt(), any(), any());
    }

    // ============= Дубликаты =============

    @Test
    @DisplayName("Дубликат с тем же payload (по event_id): тихий skip, без повторной выдачи")
    void process_duplicateSamePayload_byEventId_skips() {
        when(inboxRepository.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(0);
        when(inboxRepository.findByEventId(eventId))
                .thenReturn(Optional.of(inboxEntity(sha256(rawBody))));

        processor.process(event, rawBody); // не бросает

        verify(userRepository, never()).findByExternalIdForUpdate(any());
        verify(entitlementService, never())
                .grantPurchasedPlanLocked(any(), any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("Дубликат с тем же payload (fallback payment_id+event_type): без выдачи")
    void process_duplicateSamePayload_fallbackLookup_skips() {
        when(inboxRepository.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(0);
        when(inboxRepository.findByEventId(eventId)).thenReturn(Optional.empty());
        when(inboxRepository.findByPaymentIdAndEventType(paymentId, "payment.succeeded"))
                .thenReturn(Optional.of(inboxEntity(sha256(rawBody))));

        processor.process(event, rawBody);

        verify(inboxRepository).findByPaymentIdAndEventType(paymentId, "payment.succeeded");
        verify(entitlementService, never())
                .grantPurchasedPlanLocked(any(), any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("Collision: тот же event_id, но ДРУГОЙ payload -> exception, без выдачи")
    void process_collisionDifferentPayload_throws() {
        String json = "{\"event_id\":\"" + eventId + "\",\"plan_code\":\"hacked\"}";
        byte[] otherBody = json.getBytes(StandardCharsets.UTF_8);

        when(inboxRepository.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(0);
        when(inboxRepository.findByEventId(eventId))
                .thenReturn(Optional.of(inboxEntity(sha256(otherBody))));

        assertThatThrownBy(() -> processor.process(event, rawBody))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("payload mismatch");

        verify(entitlementService, never())
                .grantPurchasedPlanLocked(any(), any(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("insert=0, но запись не найдена: тихий return, без выдачи")
    void process_insertZeroNoRecord_skips() {
        when(inboxRepository.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(0);
        when(inboxRepository.findByEventId(eventId)).thenReturn(Optional.empty());
        when(inboxRepository.findByPaymentIdAndEventType(paymentId, "payment.succeeded"))
                .thenReturn(Optional.empty());

        processor.process(event, rawBody);

        verify(entitlementService, never())
                .grantPurchasedPlanLocked(any(), any(), anyInt(), any(), any());
    }


    @Test
    @DisplayName("Новый event, но юзера нет: exception с uid, без выдачи")
    void process_missingUser_throws() {
        when(inboxRepository.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(1);
        when(userRepository.findByExternalIdForUpdate(uid.toString()))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> processor.process(event, rawBody))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(uid.toString());

        verify(entitlementService, never())
                .grantPurchasedPlanLocked(any(), any(), anyInt(), any(), any());
    }

    // ============= helpers =============

    private PaymentCallbackInboxEntity inboxEntity(byte[] hash) {
        return PaymentCallbackInboxEntity.builder()
                .eventId(eventId)
                .paymentId(paymentId)
                .eventType("payment.succeeded")
                .uid(uid.toString())
                .planId(1L)
                .planCode("pro_month")
                .durationDays(30)
                .paidAt(paidAt)
                .payloadSha256(hash)
                .build();
    }

    private static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}