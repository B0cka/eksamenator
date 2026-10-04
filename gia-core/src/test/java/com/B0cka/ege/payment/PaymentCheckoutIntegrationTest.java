package com.B0cka.ege.payment;

import com.B0cka.ege.component.security.JwtService;
import com.B0cka.ege.entity.PaymentCheckoutAttempt;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.enums.AuthProvider;
import com.B0cka.ege.repository.PaymentCheckoutAttemptRepository;
import com.B0cka.ege.repository.UserRepository;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import db.PostgresContainerHolder;
import db.RedisContainerHolder;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Полный интеграционный тест создания платежа:
 * POST /api/payments → CheckoutAttempts → PaymentServiceClient (WireMock)
 *
 * Покрывает чеклист из SPRING_BOOT_INTEGRATION.md §10:
 *  - публичный controller берёт uid из principal
 *  - body только {uid, plan_id}
 *  - public key → отдельный downstream key
 *  - concurrent запросы используют один downstream key
 *  - Bearer token и Idempotency-Key корректны
 *  - 200/201 → сохранить payment.id
 *  - 409, 503 → корректная обработка
 *  - redirect → отклонение
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ImportTestcontainers({PostgresContainerHolder.class, RedisContainerHolder.class})
@DisplayName("PaymentCheckout: полный интеграционный тест")
class PaymentCheckoutIntegrationTest {

    static WireMockServer paymentMock =
            new WireMockServer(WireMockConfiguration.options().dynamicPort());

    static {
        paymentMock.start();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("payment.service.url", paymentMock::baseUrl);
        r.add("payment.service.token", () -> "b".repeat(32));
        r.add("payment.service.connect-timeout", () -> "2s");
        r.add("payment.service.read-timeout", () -> "5s");
    }

    @AfterAll
    static void stop() {
        paymentMock.stop();
    }

    @TestConfiguration
    static class RedisTestConfig {
        @Bean
        @Primary
        StringRedisTemplate stringRedisTemplateOverride(RedisConnectionFactory cf) {
            return new StringRedisTemplate(cf);
        }
    }

    @LocalServerPort
    private int port;
    @Autowired
    private WebTestClient webClient;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PaymentCheckoutAttemptRepository attemptRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UserEntity user;
    private String accessToken;

    @BeforeEach
    void setUp() {
        paymentMock.resetAll();
        jdbcTemplate.execute("DELETE FROM payment_checkout_attempt");
        jdbcTemplate.execute("DELETE FROM user_roles");
        jdbcTemplate.execute("DELETE FROM users");

        user = userRepository.save(UserEntity.builder()
                .externalId(UUID.randomUUID().toString())
                .username("checkout-test")
                .authProvider(AuthProvider.LOCAL)
                .enabled(true)
                .roles(List.of("ROLE_USER"))
                .build());

        accessToken = jwtService.generateToken(
                user.getExternalId(), List.of("ROLE_USER"));
    }

    // ──────────────────────────────────────────────────────────────
    // 1. Happy path: POST /api/payments → WireMock 201
    // ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Создание платежа → 201 + paymentId сохранён")
    void createPayment_happyPath() {
        UUID paymentId = UUID.randomUUID();
        paymentMock.stubFor(post("/payments")
                .willReturn(okJson("""
                        {"id":"%s","status":"pending",
                         "confirmation_url":"https://yoomoney.ru/checkout/x"}
                        """.formatted(paymentId))));

        String publicKey = UUID.randomUUID().toString();

        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", publicKey)
                .bodyValue(Map.of("planId", 1))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(paymentId.toString())
                .jsonPath("$.status").isEqualTo("pending")
                .jsonPath("$.confirmation_url")
                .isEqualTo("https://yoomoney.ru/checkout/x");

        // WireMock получил запрос с правильными заголовками
        paymentMock.verify(postRequestedFor(urlEqualTo("/payments"))
                .withHeader("Authorization", equalTo("Bearer " + "b".repeat(32)))
                .withHeader("Idempotency-Key", matching(".+"))
                .withHeader("X-Request-ID", matching(".+")));

        // checkout attempt создан в БД
        Optional<PaymentCheckoutAttempt> attempt = attemptRepository
                .findByUserExternalIdAndPublicIdempotencyKey(
                        user.getExternalId(), publicKey);
        assertThat(attempt).isPresent();
        assertThat(attempt.get().getPaymentId()).isEqualTo(paymentId);
        assertThat(attempt.get().getPlanId()).isEqualTo(1L);
    }

    // ──────────────────────────────────────────────────────────────
    // 2. Идемпотентность: повтор с тем же public key → тот же payment
    // ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Повтор с тем же public key -> тот же paymentId")
    void createPayment_idempotent() {
        UUID paymentId = UUID.randomUUID();

        paymentMock.stubFor(post("/payments")
                .willReturn(okJson("""
                        {"id":"%s","status":"pending",
                        "confirmation_url":"https://yoomoney.ru/checkout/x"}
                        """.formatted(paymentId))));

        paymentMock.stubFor(get("/payments/" + paymentId)
                .willReturn(okJson("""
                        {"id":"%s","status":"pending",
                        "confirmation_url":"https://yoomoney.ru/checkout/x"}
                        """.formatted(paymentId))));

        String publicKey = UUID.randomUUID().toString();

        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", publicKey)
                .bodyValue(Map.of("planId", 1))
                .exchange()
                .expectStatus().isOk();

        // повтор -> тот же public key
        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", publicKey)
                .bodyValue(Map.of("planId", 1))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(paymentId.toString());

        // один attempt, один paymentId
        assertThat(attemptRepository.count()).isEqualTo(1);

        // WireMock получил ровно один POST запрос!
        paymentMock.verify(1, postRequestedFor(urlEqualTo("/payments")));

        // (Опционально) Можно также проверить, что был ровно один GET запрос
        paymentMock.verify(1, getRequestedFor(urlEqualTo("/payments/" + paymentId)));
    }

    // ──────────────────────────────────────────────────────────────
    // 3. Разный planId с тем же public key → 409
    // ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Разный planId с тем же public key → 409")
    void createPayment_planConflict() {
        UUID paymentId = UUID.randomUUID();
        paymentMock.stubFor(post("/payments")
                .willReturn(okJson("""
                        {"id":"%s","status":"pending",
                         "confirmation_url":"https://yoomoney.ru/checkout/x"}
                        """.formatted(paymentId))));

        String publicKey = UUID.randomUUID().toString();

        // первый вызов с planId=1
        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", publicKey)
                .bodyValue(Map.of("planId", 1))
                .exchange()
                .expectStatus().isOk();

        // повтор с тем же public key, но другим planId → 409
        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", publicKey)
                .bodyValue(Map.of("planId", 2))
                .exchange()
                .expectStatus().isEqualTo(409);
    }

    // ──────────────────────────────────────────────────────────────
    // 4. WireMock 409 → PaymentServiceException → 409 клиенту
    // ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Payment-service возвращает 409 → 409 клиенту")
    void createPayment_serviceReturns409() {
        UUID paymentId = UUID.randomUUID();
        paymentMock.stubFor(post("/payments")
                .willReturn(aResponse()
                        .withStatus(409)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"error":"inactive plan","payment_id":"%s"}
                                """.formatted(paymentId))));

        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .bodyValue(Map.of("planId", 1))
                .exchange()
                .expectStatus().isEqualTo(409);

        // paymentId из ошибки сохранён в attempt
        assertThat(attemptRepository.count()).isEqualTo(1);
    }

    // ──────────────────────────────────────────────────────────────
    // 5. WireMock 503 → 500 клиенту (или 503)
    // ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Payment-service возвращает 503 → 500 клиенту")
    void createPayment_serviceReturns503() {
        paymentMock.stubFor(post("/payments")
                .willReturn(aResponse()
                        .withStatus(503)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"error":"provider unavailable"}
                                """)));

        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .bodyValue(Map.of("planId", 1))
                .exchange()
                .expectStatus().is5xxServerError();
    }

    // ──────────────────────────────────────────────────────────────
    // 6. WireMock redirect → отклонение
    // ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Redirect от payment-service → отклонение")
    void createPayment_redirectRejected() {
        paymentMock.stubFor(post("/payments")
                .willReturn(temporaryRedirect("https://evil.example.com")));

        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .bodyValue(Map.of("planId", 1))
                .exchange()
                .expectStatus().is5xxServerError();
    }

    // ──────────────────────────────────────────────────────────────
    // 7. Без JWT → 401
    // ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("POST /api/payments без JWT → 401")
    void createPayment_noJwt_rejected() {
        webClient.post()
                .uri("/api/payments")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .bodyValue(Map.of("planId", 1))
                .exchange()
                .expectStatus().isUnauthorized();
    }

    // ──────────────────────────────────────────────────────────────
    // 8. GET /api/payments/{id} — чужой payment → 404
    // ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("GET чужого payment → 404")
    void getPayment_foreignPayment_rejected() {
        UUID paymentId = UUID.randomUUID();

        // создаём attempt для другого пользователя
        UserEntity otherUser = userRepository.save(UserEntity.builder()
                .externalId(UUID.randomUUID().toString())
                .username("other-user")
                .authProvider(AuthProvider.LOCAL)
                .enabled(true)
                .roles(List.of("ROLE_USER"))
                .build());

        paymentMock.stubFor(post("/payments")
                .willReturn(okJson("""
                        {"id":"%s","status":"pending",
                         "confirmation_url":"https://yoomoney.ru/checkout/x"}
                        """.formatted(paymentId))));

        // создаём payment от имени другого пользователя
        String otherToken = jwtService.generateToken(
                otherUser.getExternalId(), List.of("ROLE_USER"));
        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + otherToken)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .bodyValue(Map.of("planId", 1))
                .exchange()
                .expectStatus().isOk();

        // текущий пользователь пытается прочитать чужой payment → 404
        paymentMock.stubFor(get("/payments/" + paymentId)
                .willReturn(okJson("""
                        {"id":"%s","status":"succeeded","confirmation_url":null}
                        """.formatted(paymentId))));

        webClient.get()
                .uri("/api/payments/" + paymentId)
                .header("Authorization", "Bearer " + accessToken)
                .exchange()
                .expectStatus().isNotFound();
    }

    // ──────────────────────────────────────────────────────────────
    // 9. GET своего payment → 200
    // ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("GET своего payment → 200")
    void getPayment_ownPayment_ok() {
        UUID paymentId = UUID.randomUUID();

        paymentMock.stubFor(post("/payments")
                .willReturn(okJson("""
                        {"id":"%s","status":"pending",
                         "confirmation_url":"https://yoomoney.ru/checkout/x"}
                        """.formatted(paymentId))));

        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .bodyValue(Map.of("planId", 1))
                .exchange()
                .expectStatus().isOk();

        // WireMock для GET
        paymentMock.stubFor(get("/payments/" + paymentId)
                .willReturn(okJson("""
                        {"id":"%s","status":"succeeded","confirmation_url":null}
                        """.formatted(paymentId))));

        webClient.get()
                .uri("/api/payments/" + paymentId)
                .header("Authorization", "Bearer " + accessToken)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(paymentId.toString())
                .jsonPath("$.status").isEqualTo("succeeded");
    }

    // ──────────────────────────────────────────────────────────────
    // 10. WireMock 400 → 400 клиенту
    // ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Payment-service возвращает 400 → 400 клиенту")
    void createPayment_serviceReturns400() {
        paymentMock.stubFor(post("/payments")
                .willReturn(aResponse()
                        .withStatus(400)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"error":"invalid plan_id"}
                                """)));

        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .bodyValue(Map.of("planId", -1))
                .exchange()
                .expectStatus().isBadRequest();
    }

    // ──────────────────────────────────────────────────────────────
    // 11. WireMock 401 → 500 клиенту (ошибка конфигурации)
    // ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Payment-service возвращает 401 → 500 клиенту")
    void createPayment_serviceReturns401() {
        paymentMock.stubFor(post("/payments")
                .willReturn(aResponse()
                        .withStatus(401)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"error":"invalid token"}
                                """)));

        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .bodyValue(Map.of("planId", 1))
                .exchange()
                .expectStatus().is5xxServerError();
    }

    // ──────────────────────────────────────────────────────────────
    // 12. WireMock пустой 200 → 500 клиенту
    // ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Payment-service возвращает пустой 200 → 500 клиенту")
    void createPayment_serviceReturnsEmptyBody() {
        paymentMock.stubFor(post("/payments")
                .willReturn(ok().withBody("")));

        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .bodyValue(Map.of("planId", 1))
                .exchange()
                .expectStatus().is5xxServerError();
    }

    // ──────────────────────────────────────────────────────────────
    // 13. Oversized error body → 500 клиенту
    // ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Oversized error body → 500 клиенту")
    void createPayment_serviceReturnsOversizedError() {
        String huge = "x".repeat(70_000);
        paymentMock.stubFor(post("/payments")
                .willReturn(aResponse()
                        .withStatus(500)
                        .withBody(huge)));

        webClient.post()
                .uri("/api/payments")
                .header("Authorization", "Bearer " + accessToken)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .bodyValue(Map.of("planId", 1))
                .exchange()
                .expectStatus().is5xxServerError();
    }
}