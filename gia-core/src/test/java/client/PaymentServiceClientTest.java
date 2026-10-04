package client;

import com.B0cka.ege.dto.response.response.PaymentResponse;
import com.B0cka.ege.ex.PaymentServiceException;
import com.B0cka.ege.service.client.PaymentServiceClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.*;

@WireMockTest(httpPort = 0)
@DisplayName("PaymentServiceClient: HTTP-интеграция")
class PaymentServiceClientTest {

    private PaymentServiceClient client;
    private ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp(WireMockRuntimeInfo wmRuntimeInfo) {
        // Явно указываем версию HTTP/1.1, чтобы избежать конфликтов протоколов с WireMock
        java.net.http.HttpClient javaHttpClient = java.net.http.HttpClient.newBuilder()
                .version(java.net.http.HttpClient.Version.HTTP_1_1) // <--- ФИКСИТ EOF И RST_STREAM
                .followRedirects(java.net.http.HttpClient.Redirect.NEVER) // <--- ФИКСИТ РЕДИРЕКТЫ
                .build();

        org.springframework.http.client.JdkClientHttpRequestFactory requestFactory =
                new org.springframework.http.client.JdkClientHttpRequestFactory(javaHttpClient);

        RestClient restClient = RestClient.builder()
                .baseUrl(wmRuntimeInfo.getHttpBaseUrl())
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer test-token")
                .build();

        client = new PaymentServiceClient(restClient, mapper);
    }


    @Test
    @DisplayName("201 Created → возвращает PaymentResponse с confirmation_url")
    void createPayment_success_201() {
        UUID uid = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        String body = """
                {"id":"%s","status":"pending","confirmation_url":"https://yoomoney.ru/checkout/abc"}
                """.formatted(paymentId);

        stubFor(post(urlEqualTo("/payments"))
                .withHeader("Idempotency-Key", equalTo("idem-1"))
                .withHeader("X-Request-ID", equalTo("req-1"))
                .withRequestBody(matchingJsonPath("$.uid", equalTo(uid.toString())))
                .withRequestBody(matchingJsonPath("$.plan_id", equalTo("1")))
                .willReturn(aResponse()
                        .withStatus(201)
                        .withHeader("Content-Type", "application/json")
                        .withBody(body)));

        PaymentResponse resp = client.createPayment(uid, 1L, "idem-1", "req-1");

        assertThat(resp.id()).isEqualTo(paymentId);
        assertThat(resp.status()).isEqualTo("pending");
        assertThat(resp.confirmationUrl()).isEqualTo(URI.create("https://yoomoney.ru/checkout/abc"));

        verify(postRequestedFor(urlEqualTo("/payments"))
                .withHeader("Authorization", equalTo("Bearer test-token")));
    }

    @Test
    @DisplayName("200 OK → возвращает существующий intent (идемпотентный повтор)")
    void createPayment_success_200_existing() {
        UUID uid = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();

        stubFor(post(urlEqualTo("/payments"))
                .willReturn(okJson("""
                        {"id":"%s","status":"pending","confirmation_url":"https://yoomoney.ru/x"}
                        """.formatted(paymentId))));

        PaymentResponse resp = client.createPayment(uid, 1L, "same-key", "req-2");
        assertThat(resp.id()).isEqualTo(paymentId);
    }

    @Test
    @DisplayName("409 Conflict → PaymentServiceException с paymentId из error body")
    void createPayment_error_409_with_payment_id() {
        UUID uid = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();

        stubFor(post(urlEqualTo("/payments"))
                .willReturn(aResponse()
                        .withStatus(409)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"error":"inactive plan","payment_id":"%s"}
                                """.formatted(paymentId))));

        assertThatThrownBy(() -> client.createPayment(uid, 1L, "k", "r"))
                .isInstanceOf(PaymentServiceException.class)
                .satisfies(ex -> {
                    PaymentServiceException pse = (PaymentServiceException) ex;
                    assertThat(pse.status()).isEqualTo(409);
                    assertThat(pse.paymentId()).isEqualTo(paymentId);
                    assertThat(pse.getMessage()).contains("inactive plan");
                });
    }

    @Test
    @DisplayName("503 Service Unavailable → exception с null paymentId")
    void createPayment_error_503() {
        UUID uid = UUID.randomUUID();

        stubFor(post(urlEqualTo("/payments"))
                .willReturn(serverError()
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {"error":"provider unavailable"}
                                """)));

        assertThatThrownBy(() -> client.createPayment(uid, 1L, "k", "r"))
                .isInstanceOf(PaymentServiceException.class)
                .satisfies(ex -> {
                    PaymentServiceException pse = (PaymentServiceException) ex;
                    assertThat(pse.status()).isEqualTo(500);
                    assertThat(pse.paymentId()).isNull();
                });
    }

    @Test
    @DisplayName("3xx redirect → отклоняется (не следует редиректу)")
    void createPayment_redirect_rejected() {
        UUID uid = UUID.randomUUID();

        stubFor(post(urlEqualTo("/payments"))
                .willReturn(temporaryRedirect("https://evil.example.com")));

        assertThatThrownBy(() -> client.createPayment(uid, 1L, "k", "r"))
                .isInstanceOf(PaymentServiceException.class)
                .satisfies(ex -> assertThat(((PaymentServiceException) ex).status()).isEqualTo(302));
    }

    @Test
    @DisplayName("Пустой body при ошибке → fallback PaymentError")
    void createPayment_empty_error_body() {
        UUID uid = UUID.randomUUID();

        stubFor(post(urlEqualTo("/payments"))
                .willReturn(aResponse()
                        .withStatus(500)
                        .withBody("")));

        assertThatThrownBy(() -> client.createPayment(uid, 1L, "k", "r"))
                .isInstanceOf(PaymentServiceException.class);
    }

    @Test
    @DisplayName("Oversized error body (>64KB) → безопасное исключение")
    void createPayment_oversized_error_body() {
        UUID uid = UUID.randomUUID();
        String huge = "x".repeat(70_000);

        stubFor(post(urlEqualTo("/payments"))
                .willReturn(aResponse()
                        .withStatus(500)
                        .withBody(huge)));

        assertThatThrownBy(() -> client.createPayment(uid, 1L, "k", "r"))
                .isInstanceOf(PaymentServiceException.class)
                .hasMessageContaining("oversized");
    }

    @Test
    @DisplayName("getPayment: 200 OK с тем же форматом")
    void getPayment_success() {
        UUID paymentId = UUID.randomUUID();

        stubFor(get(urlEqualTo("/payments/" + paymentId))
                .withHeader("X-Request-ID", equalTo("r"))
                .willReturn(okJson("""
                        {"id":"%s","status":"succeeded","confirmation_url":null}
                        """.formatted(paymentId))));

        PaymentResponse resp = client.getPayment(paymentId, "r");
        assertThat(resp.status()).isEqualTo("succeeded");
    }

    @Test
    @DisplayName("Пустой успешный body → PaymentServiceException (безопасная ошибка)")
    void createPayment_empty_success_body() {
        UUID uid = UUID.randomUUID();

        stubFor(post(urlEqualTo("/payments"))
                .willReturn(ok().withBody("")));

        assertThatThrownBy(() -> client.createPayment(uid, 1L, "k", "r"))
                .isInstanceOf(PaymentServiceException.class);
    }
}