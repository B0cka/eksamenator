package com.B0cka.ege.controller;

import com.B0cka.ege.component.cache.EntitlementCache;
import com.B0cka.ege.component.cache.TaskExternalIdCache;
import com.B0cka.ege.enums.TaskMode;
import com.B0cka.ege.service.AdminServiceLink;
import com.B0cka.ege.service.TaskExportService;
import com.B0cka.ege.service.TaskImportService;
import com.B0cka.ege.service.ImageExportService;
import com.B0cka.ege.service.ImageImportService;
import com.B0cka.ege.service.FipiPipelineService;
import com.B0cka.ege.service.impl.CheckServiceImpl;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import java.util.stream.Stream;
import com.B0cka.ege.component.cache.TaskIdCache;
import com.B0cka.ege.component.cache.UserProgressCache;
import com.B0cka.ege.component.security.JwtAuthenticationFilter;
import com.B0cka.ege.component.security.JwtService;
import com.B0cka.ege.component.security.PaymentCallbackHmacFilter;
import com.B0cka.ege.component.security.SecurityConfig;
import com.B0cka.ege.config.FlowProperties;
import com.B0cka.ege.config.JacksonConfig;
import com.B0cka.ege.config.PaymentIntegrationProperties;
import com.B0cka.ege.dto.request.payment.PaymentSucceededCallback;
import com.B0cka.ege.entity.AppEventEntity;
import com.B0cka.ege.enums.AppEventType;
import com.B0cka.ege.repository.AppEventRepository;
import com.B0cka.ege.service.impl.StatsServiceImpl;
import com.B0cka.ege.entity.EntitlementEntity;
import com.B0cka.ege.entity.ImageEntity;
import com.B0cka.ege.entity.PaymentCallbackInboxEntity;
import com.B0cka.ege.entity.PaymentCheckoutAttempt;
import com.B0cka.ege.entity.SolvedTaskEntity;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.entity.VariantAnswerEntity;
import com.B0cka.ege.entity.VariantEntity;
import com.B0cka.ege.entity.VariantSubmissionEntity;
import com.B0cka.ege.ex.handler.CustomAccessDeniedHandler;
import com.B0cka.ege.ex.handler.CustomAuthenticationEntryPoint;
import com.B0cka.ege.ex.handler.GlobalExceptionHandler;
import com.B0cka.ege.repository.AnalyticsRepository;
import com.B0cka.ege.repository.EntitlementRepository;
import com.B0cka.ege.repository.PaymentCallbackInboxRepository;
import com.B0cka.ege.repository.PaymentCheckoutAttemptRepository;
import com.B0cka.ege.repository.SolvedTaskRepository;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.repository.UserRepository;
import com.B0cka.ege.service.client.PaymentServiceClient;
import com.B0cka.ege.service.flow.FlowPolicy;
import com.B0cka.ege.service.impl.TaskHistoryService;
import com.B0cka.ege.service.impl.TaskServiceImpl;
import com.B0cka.ege.service.paymentService.impl.CheckoutAttempts;
import com.B0cka.ege.service.paymentService.impl.EntitlementServiceImpl;
import com.B0cka.ege.service.paymentService.impl.PaymentCallbackProcessor;
import com.B0cka.ege.service.paymentService.impl.PaymentServiceImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.Filter;
import liquibase.integration.spring.SpringLiquibase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.MapPropertySource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockServletContext;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.support.OpenEntityManagerInViewInterceptor;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.testcontainers.containers.PostgreSQLContainer;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.sql.DataSource;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Real application services, security, JPA and migrations; only external payment transport/caches are mocked. */
class FlowPaymentJourneyIntegrationTest {
    private static final String CALLBACK_SECRET = "flow-journey-test-callback-secret-00000000";
    private static final String SERVICE_TOKEN = "flow-journey-test-service-token-000000000";
    private static final JourneyClock CLOCK = new JourneyClock();
    private static AnnotationConfigWebApplicationContext context;
    private static PostgreSQLContainer<?> postgres;
    private static DataSource dataSource;
    private static JdbcTemplate admin;
    private static String schema;
    private static MockRestServiceServer paymentServer;
    private static MockMvc mvc;
    private static ObjectMapper json;
    private static JwtService jwt;
    private static SolvedTaskRepository solved;
    private static EntitlementRepository entitlements;
    private static PaymentCallbackInboxRepository inbox;
    private static PaymentCheckoutAttemptRepository attempts;
    private static AppEventRepository events;
    private String user;
    private String token;

    @BeforeAll
    static void startApplicationSlice() {
        // An optional local PostgreSQL URL supports environments without Docker.
        // Each run owns a random schema; it never clears the supplied database's existing tables.
        String url = System.getProperty("flow.test.jdbc-url");
        String username = System.getProperty("flow.test.jdbc-user", "postgres");
        String password = System.getProperty("flow.test.jdbc-password", "");
        if (url == null) {
            postgres = new PostgreSQLContainer<>("postgres:16");
            postgres.start();
            url = postgres.getJdbcUrl();
            username = postgres.getUsername();
            password = postgres.getPassword();
        }
        admin = new JdbcTemplate(new DriverManagerDataSource(url, username, password));
        schema = "flow_journey_" + UUID.randomUUID().toString().replace("-", "");
        admin.execute("CREATE SCHEMA " + schema);
        dataSource = new DriverManagerDataSource(url + (url.contains("?") ? "&" : "?")
                + "currentSchema=" + schema, username, password);
        if (Boolean.getBoolean("flow.perf")) {
            dataSource = FlowPerformanceProbe.pooled(url + (url.contains("?") ? "&" : "?")
                    + "currentSchema=" + schema, username, password);
        }
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("flow-journey-test", Map.of(
                "secret.key", Base64.getEncoder().encodeToString(new byte[32]), "secret.expiration", "3600000")));
        context.register(WebConfig.class);
        if (Boolean.getBoolean("flow.perf")) context.register(FlowPerformanceProbe.Config.class);
        context.refresh();
        json = context.getBean(ObjectMapper.class);
        jwt = context.getBean(JwtService.class);
        solved = context.getBean(SolvedTaskRepository.class);
        entitlements = context.getBean(EntitlementRepository.class);
        inbox = context.getBean(PaymentCallbackInboxRepository.class);
        attempts = context.getBean(PaymentCheckoutAttemptRepository.class);
        events = context.getBean(AppEventRepository.class);
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
    }

    @AfterAll
    static void stopApplicationSlice() {
        try {
            if (context != null) context.close();
        } finally {
            try {
                if (admin != null && schema != null) admin.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            } finally {
                if (Boolean.getBoolean("flow.perf")) FlowPerformanceProbe.close();
                if (postgres != null) postgres.stop();
                SecurityContextHolder.clearContext();
            }
        }
    }

    @BeforeEach
    void seedFreeUserAndContent() {
        paymentServer.reset();
        reset(context.getBean(TaskIdCache.class), context.getBean(UserProgressCache.class),
                context.getBean(EntitlementCache.class), context.getBean(TaskExternalIdCache.class),
                context.getBean(AdminServiceLink.class), context.getBean(TaskImportService.class),
                context.getBean(ImageImportService.class), context.getBean(FipiPipelineService.class));
        CLOCK.now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        new JdbcTemplate(dataSource).execute("TRUNCATE TABLE app_events, solved_tasks, payment_callback_inbox, "
                + "payment_checkout_attempt, entitlements, ege_tasks, users CASCADE");
        user = createUser();
        token = jwt.generateToken(user, List.of("ROLE_USER"));
        TaskRepository tasks = context.getBean(TaskRepository.class);
        for (long grade : new long[] {9, 11}) {
            for (int i = 0; i < 16; i++) {
                tasks.save(TaskEntity.builder().grade(grade).subject("rus").taskType("8")
                        .externalId(UUID.randomUUID().toString()).source("TEST").answer("1")
                        .questionHtml("<p>Вопрос</p>").solutionHtml("<p>Решение</p>").build());
            }
        }
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "flow.perf", matches = "true")
    void measureFlowAndBankPerformance() throws Exception {
        FlowPerformanceProbe.run(context, mvc, dataSource, CLOCK.instant(), user);
    }


    @Test
    void freeLimitThenCheckoutAndCallbackUnlockFlowWithTheSameJwt() throws Exception {
        exhaustFree();
        for (int i = 0; i < 3; i++) {
            JsonNode bank = body(mvc.perform(authorized(get("/ege/tasks/8/1/rus")))
                    .andExpect(status().isOk()).andReturn());
            assertTrue(bank.isArray());
            assertEquals(1, bank.size());
        }
        assertEquals(8, flowCount());
        assertEquals(3, solved.findAll().stream().filter(row -> !row.isMyself()
                && row.getMode() == com.B0cka.ege.enums.TaskMode.BANK).count());

        assertEquals(1, eventCount(AppEventType.FLOW_STARTED));
        assertEquals(1, eventCount(AppEventType.FLOW_LIMIT_REACHED));
        clientEvent("FLOW_CONTINUE_CLICKED", null, 204);
        clientEvent("FLOW_CONTINUE_CLICKED", null, 204);
        UUID payment = checkout();
        clientEvent("FLOW_CHECKOUT_OPENED", payment, 204);
        clientEvent("FLOW_CHECKOUT_OPENED", payment, 204);
        JsonNode beforePayment = report();
        assertEquals(1, beforePayment.path("checkoutOpenedUsers").asLong());
        assertEquals(0, beforePayment.path("confirmedPaymentUsers").asLong());
        assertEquals(0, beforePayment.path("paidFlowTaskUsers").asLong());
        assertEquals("DAILY_COMPLETED", next("ege").path("state").asText());
        byte[] event = event(payment, user);
        callback(event, true, 204);
        EntitlementEntity granted = entitlements.findByUserExternalId(user).orElseThrow();
        assertEquals(payment, granted.getSourcePaymentId());
        assertTrue(granted.getExpiresAt().isAfter(CLOCK.instant()));
        assertEquals(1, inbox.count());

        for (int i = 0; i < 3; i++) {
            JsonNode afterPayment = next("ege");
            assertEquals("TASK", afterPayment.path("state").asText());
            assertTrue(afterPayment.get("remainingFree").isNull());
        }
        assertEquals(11, flowCount());
        assertEquals(3, eventCount(AppEventType.FLOW_PRO_TASK_ISSUED));
        JsonNode funnel = report();
        for (String step : List.of("startedUsers", "limitReachedUsers", "continueClickedUsers", "checkoutOpenedUsers",
                "confirmedPaymentUsers", "paidFlowTaskUsers")) {
            assertEquals(1, funnel.path(step).asLong(), step);
        }
        for (AppEventEntity recorded : events.findAll()) {
            assertEquals(user, recorded.getUserId());
            JsonNode properties = json.readTree(recorded.getProperties());
            assertEquals(CLOCK.instant().atZone(ZoneId.of("Europe/Moscow")).toLocalDate().toString(),
                    properties.path("productDate").asText());
            assertEquals(FlowPolicy.ALGORITHM_VERSION, properties.path("algorithmVersion").asText());
            if (recorded.getEventType().equals("FLOW_CHECKOUT_OPENED")
                    || recorded.getEventType().equals("FLOW_PRO_TASK_ISSUED")) {
                assertEquals(3, properties.size());
                assertEquals(payment.toString(), properties.path("paymentId").asText());
            } else {
                assertEquals(2, properties.size());
                assertFalse(properties.has("paymentId"));
            }
        }
        // Re-delivery is acknowledged without granting the same purchase twice.
        callback(event, true, 204);
        assertEquals(granted.getExpiresAt(), entitlements.findByUserExternalId(user).orElseThrow().getExpiresAt());
        assertEquals(1, inbox.count());
        paymentServer.verify();
    }

    @Test
    void invalidCallbackAndAnotherUsersPurchaseCannotUnlockThisUser() throws Exception {
        exhaustFree();
        byte[] own = event(UUID.randomUUID(), user);
        callback(own, false, 401);
        assertEquals(0, inbox.count());
        assertTrue(entitlements.findByUserExternalId(user).isEmpty());
        assertEquals("DAILY_COMPLETED", next("ege").path("state").asText());

        String other = createUser();
        callback(event(UUID.randomUUID(), other), true, 204);
        assertTrue(entitlements.findByUserExternalId(other).isPresent());
        assertTrue(entitlements.findByUserExternalId(user).isEmpty());
        assertEquals("DAILY_COMPLETED", next("ege").path("state").asText());
    }

    @Test
    void callbackFailureRollsBackInboxAndEntitlementAndAllowsRetry() throws Exception {
        exhaustFree();
        byte[] event = event(UUID.randomUUID(), user);
        EntitlementCache cache = context.getBean(EntitlementCache.class);
        doThrow(new DataAccessResourceFailureException("cache offline"))
                .when(cache).setPaymentRole(eq(user), anyString());
        callback(event, true, 503);
        assertEquals(0, inbox.count());
        assertTrue(entitlements.findByUserExternalId(user).isEmpty());
        assertEquals("DAILY_COMPLETED", next("ege").path("state").asText());

        reset(cache);
        callback(event, true, 204);
        assertEquals(1, inbox.count());
        assertEquals("TASK", next("ege").path("state").asText());
    }

    @Test
    void failedCheckoutDoesNotGrantProOrEraseFlowQuota() throws Exception {
        exhaustFree();
        paymentServer.expect(requestTo("http://payment.test/payments"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE)
                        .contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"provider unavailable\"}"));
        mvc.perform(authorized(post("/api/payments")).header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"planId\":1}"))
                .andExpect(status().isServiceUnavailable());
        assertTrue(entitlements.findByUserExternalId(user).isEmpty());
        assertEquals("DAILY_COMPLETED", next("ege").path("state").asText());
        assertEquals(8, flowCount());
        paymentServer.verify();
    }

    @Test
    void quotaIsSharedAcrossGradesAndResetsAtTheProductDayBoundary() throws Exception {
        CLOCK.now = Instant.parse("2026-01-20T20:59:59Z");
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 8; i++) {
            JsonNode task = next(i % 2 == 0 ? "ege" : "oge");
            assertEquals("TASK", task.path("state").asText());
            assertEquals(7 - i, task.path("remainingFree").asInt());
            assertTrue(ids.add(task.path("task").path("id").asText()));
        }
        assertEquals("DAILY_COMPLETED", next("ege").path("state").asText());
        assertEquals("DAILY_COMPLETED", next("oge").path("state").asText());
        CLOCK.now = CLOCK.now.plusSeconds(1);
        JsonNode nextDay = next("ege");
        assertEquals("TASK", nextDay.path("state").asText());
        assertEquals(7, nextDay.path("remainingFree").asInt());
        assertFalse(ids.contains(nextDay.path("task").path("id").asText()));
        assertEquals(9, solved.count());
        assertEquals(1, flowCount());
        assertEquals(2, eventCount(AppEventType.FLOW_STARTED));
        assertEquals(1, eventCount(AppEventType.FLOW_LIMIT_REACHED));
        Set<String> dates = new HashSet<>();
        for (AppEventEntity recorded : events.findAll()) {
            dates.add(json.readTree(recorded.getProperties()).path("productDate").asText());
        }
        assertEquals(Set.of("2026-01-20", "2026-01-21"), dates);
    }

    @Test
    void expiredEntitlementCannotBeOverriddenByPremiumJwtRole() throws Exception {
        exhaustFree();
        entitlements.save(EntitlementEntity.builder().userExternalId(user).planCode("TEST_PRO")
                .expiresAt(CLOCK.instant()).sourcePaymentId(UUID.randomUUID()).build());
        token = jwt.generateToken(user, List.of("ROLE_USER", "ROLE_SWAGA_PAYMENT"));
        assertEquals("DAILY_COMPLETED", next("ege").path("state").asText());
        assertEquals(8, flowCount());
    }

    @Test
    void clientCannotForgeServerEventsPropertiesOrForeignCheckout() throws Exception {
        for (String type : List.of("FLOW_STARTED", "FLOW_LIMIT_REACHED", "FLOW_PRO_TASK_ISSUED",
                "PAYMENT_CONFIRMED", "AUTH_LOGIN", "anything")) {
            clientEvent(type, null, 400);
        }
        clientEvent("FLOW_CHECKOUT_OPENED", null, 400);
        clientEvent("FLOW_CONTINUE_CLICKED", UUID.randomUUID(), 400);
        mvc.perform(authorized(post("/stats/flow")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"FLOW_CONTINUE_CLICKED\",\"grade\":11,\"subject\":\"rus\","
                                + "\"properties\":{\"productDate\":\"2000-01-01\"}}"))
                .andExpect(status().isBadRequest());
        for (String payload : List.of("{}", "{", "{\"eventType\":\"FLOW_CONTINUE_CLICKED\",\"grade\":7,\"subject\":\"rus\"}")) {
            mvc.perform(authorized(post("/stats/flow")).contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isBadRequest());
        }
        UUID foreign = UUID.randomUUID();
        attempts.save(PaymentCheckoutAttempt.builder().userExternalId(createUser()).planId(1L)
                .publicIdempotencyKey(UUID.randomUUID().toString()).serviceIdempotencyKey(UUID.randomUUID().toString())
                .paymentId(foreign).createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build());
        clientEvent("FLOW_CHECKOUT_OPENED", foreign, 404);
        assertEquals(0, events.count());
    }

    @Test
    void funnelReportIsAdminOnlyAndKeepsExistingStatsAvailable() throws Exception {
        mvc.perform(get("/stats/flow")).andExpect(status().isUnauthorized());
        mvc.perform(authorized(get("/stats/flow"))).andExpect(status().isForbidden());
        mvc.perform(post("/stats/flow").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"FLOW_CONTINUE_CLICKED\",\"grade\":11,\"subject\":\"rus\"}"))
                .andExpect(status().isUnauthorized());
        JsonNode legacy = body(mvc.perform(get("/stats").header("Authorization", "Bearer "
                        + jwt.generateToken(user, List.of("ROLE_GOD_MODE"))))
                .andExpect(status().isOk()).andReturn());
        assertEquals(AppEventType.values().length, legacy.path("events").size());
        assertEquals(0, report().path("startedUsers").asLong());
    }

    @Test
    void noContentProducesNoStartEventAndBankDoesNotEnterFlowFunnel() throws Exception {
        mvc.perform(authorized(get("/ege/tasks/8/1/rus"))).andExpect(status().isOk());
        assertEquals(0, events.count());
        new JdbcTemplate(dataSource).execute("TRUNCATE TABLE ege_tasks CASCADE");
        assertEquals("NO_TASKS_AVAILABLE", next("ege").path("state").asText());
        assertEquals(0, events.count());
    }

    @Test
    void failedServerEventRollsBackIssuanceInsteadOfRecordingAPhantomStart() throws Exception {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("ALTER TABLE app_events ADD CONSTRAINT reject_test_start CHECK (event_type <> 'FLOW_STARTED')");
        try {
            mvc.perform(authorized(post("/ege/tasks/flow/next")).param("subject", "rus"))
                    .andExpect(status().isServiceUnavailable());
            assertEquals(0, solved.count());
            assertEquals(0, events.count());
        } finally {
            jdbc.execute("ALTER TABLE app_events DROP CONSTRAINT reject_test_start");
        }
        assertEquals("TASK", next("ege").path("state").asText());
        assertEquals(1, eventCount(AppEventType.FLOW_STARTED));
    }

    @Test
    void reportUsesInboxOwnerAndEventScopeInsteadOfTrustingPaymentReferences() throws Exception {
        String other = createUser();
        UUID paid = UUID.randomUUID();
        callback(event(paid, other), true, 204);
        // Historical inconsistent data must not attribute another user's paid callback to this user.
        for (String type : List.of("FLOW_CHECKOUT_OPENED", "FLOW_PRO_TASK_ISSUED")) {
            events.save(AppEventEntity.builder().userId(user).grade(11L).subject("rus").eventType(type)
                    .createdAt(LocalDateTime.ofInstant(CLOCK.instant(), ZoneOffset.UTC))
                    .properties(json.writeValueAsString(Map.of("paymentId", paid.toString()))).build());
        }
        clientEvent("FLOW_CONTINUE_CLICKED", null, 204);
        JsonNode result = report();
        assertEquals(1, result.path("continueClickedUsers").asLong());
        assertEquals(0, result.path("confirmedPaymentUsers").asLong());
        assertEquals(0, result.path("paidFlowTaskUsers").asLong());
        JsonNode otherScope = body(mvc.perform(get("/stats/flow").param("grade", "9")
                        .header("Authorization", "Bearer " + jwt.generateToken(user, List.of("ROLE_GOD_MODE"))))
                .andExpect(status().isOk()).andReturn());
        assertEquals(0, otherScope.path("continueClickedUsers").asLong());
    }

    private long eventCount(AppEventType type) {
        return events.findAll().stream().filter(event -> type.name().equals(event.getEventType())).count();
    }

    private void clientEvent(String type, UUID paymentId, int expectedStatus) throws Exception {
        var payload = json.createObjectNode().put("eventType", type).put("grade", 11).put("subject", "rus");
        if (paymentId != null) payload.put("paymentId", paymentId.toString());
        mvc.perform(authorized(post("/stats/flow")).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(payload)))
                .andExpect(status().is(expectedStatus));
    }

    private JsonNode report() throws Exception {
        return body(mvc.perform(get("/stats/flow").header("Authorization", "Bearer "
                        + jwt.generateToken(user, List.of("ROLE_GOD_MODE"))))
                .andExpect(status().isOk()).andReturn());
    }

    @Test
    void issuedTaskImagesAndExistingProgressStayIsolatedAndDoNotSpendExtraQuota() throws Exception {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("""
                INSERT INTO task_images (task_id, kind, position, url)
                SELECT id, 'FIGURE', 1, 'https://content.example.test/figure.svg'
                FROM ege_tasks WHERE grade = 11 AND subject = 'rus'
                """);
        JsonNode first = next("ege");
        assertEquals("TASK", first.path("state").asText());
        assertEquals("EXPLORE", first.path("reason").asText());
        JsonNode task = first.path("task");
        assertTrue(task.isObject());
        assertEquals(1, task.path("images").size());
        assertEquals("https://content.example.test/figure.svg", task.path("images").get(0).path("url").asText());
        assertFalse(task.path("answer").asText().isBlank());
        assertFalse(task.path("solutionHtml").asText().isBlank());
        long taskId = jdbc.queryForObject("SELECT id FROM ege_tasks WHERE external_id = ?", Long.class,
                task.path("id").asText());
        when(context.getBean(TaskExternalIdCache.class).getTaskId(11L, "rus", task.path("id").asText()))
                .thenReturn(taskId);
        String otherUser = createUser();
        var payload = json.createObjectNode().put("subject", "rus").put("grade", 11).put("type", "8")
                .put("externalId", task.path("id").asText()).put("source", "TEST")
                .put("right", true).put("userAnswer", "1");
        mvc.perform(authorized(post("/progress/preservation")).param("userId", otherUser)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(payload)))
                .andExpect(status().isOk());
        assertEquals(1, flowCount());
        var answers = solved.findAll().stream().filter(SolvedTaskEntity::isMyself).toList();
        assertEquals(1, answers.size());
        assertEquals(user, answers.getFirst().getUserId());
        assertEquals("1", answers.getFirst().getUserAnswer());
        assertEquals(Boolean.TRUE, answers.getFirst().getCorrect());
        assertEquals(TaskMode.BANK, answers.getFirst().getMode());
        assertEquals(1, context.getBean(AnalyticsRepository.class).findRecentTypeStats(user, 11L, "rus")
                .getFirst().getAttemptCount());
        assertEquals(0, context.getBean(AnalyticsRepository.class).findRecentTypeStats(otherUser, 11L, "rus")
                .getFirst().getAttemptCount());

        JsonNode ownHistory = body(mvc.perform(authorized(get("/progress/history")).param("userId", otherUser))
                .andExpect(status().isOk()).andReturn());
        assertEquals(1, ownHistory.size());
        JsonNode foreignHistory = body(mvc.perform(get("/progress/history").param("userId", user)
                        .header("Authorization", "Bearer " + jwt.generateToken(otherUser, List.of("ROLE_USER"))))
                .andExpect(status().isOk()).andReturn());
        assertEquals(0, foreignHistory.size());
        JsonNode foreignFlow = body(mvc.perform(post("/ege/tasks/flow/next").param("subject", "rus")
                        .param("userId", user).header("Authorization", "Bearer "
                                + jwt.generateToken(otherUser, List.of("ROLE_USER"))))
                .andExpect(status().isOk()).andReturn());
        assertEquals("EXPLORE", foreignFlow.path("reason").asText());
        assertEquals(7, foreignFlow.path("remainingFree").asInt());
        assertEquals(1, flowCount());
        assertEquals(1, solved.findAll().stream().filter(row -> !row.isMyself()
                && row.getMode() == TaskMode.FLOW && otherUser.equals(row.getUserId())).count());

        JsonNode second = next("ege");
        assertEquals(6, second.path("remainingFree").asInt());
        assertNotEquals(task.path("id").asText(), second.path("task").path("id").asText());
        // Exercise the real BANK cleanup repository after a real BANK request.
        mvc.perform(authorized(get("/ege/tasks/8/1/rus"))).andExpect(status().isOk());
        assertEquals(1, solved.findIssuedTaskIdsByUserIdAndGradeAndSubject(user, 11L, "rus").size());
        solved.deleteIssuedTasksByUserIdAndGradeAndSubject(user, 11L, "rus");
        assertEquals(2, flowCount());
        assertEquals(1, solved.findAll().stream().filter(SolvedTaskEntity::isMyself).count());
        assertTrue(solved.findIssuedTaskIdsByUserIdAndGradeAndSubject(user, 11L, "rus").isEmpty());
        mvc.perform(authorized(get("/ege/task/" + task.path("id").asText() + "/rus")).param("source", "TEST"))
                .andExpect(status().isOk());
    }

    @Test
    void paymentStatusSuccessDoesNotGrantFlowUntilSignedCallbackAndOtherUsersCannotReadPayment() throws Exception {
        exhaustFree();
        UUID payment = checkout();
        paymentServer.verify();
        paymentServer.reset();
        paymentServer.expect(requestTo("http://payment.test/payments/" + payment))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":\"" + payment + "\",\"status\":\"succeeded\"}", MediaType.APPLICATION_JSON));
        JsonNode status = body(mvc.perform(authorized(get("/api/payments/" + payment)))
                .andExpect(status().isOk()).andReturn());
        assertEquals("succeeded", status.path("status").asText());
        assertTrue(entitlements.findByUserExternalId(user).isEmpty());
        assertEquals(0, inbox.count());
        assertEquals("DAILY_COMPLETED", next("ege").path("state").asText());
        mvc.perform(get("/api/payments/" + payment).param("userId", user)
                        .header("Authorization", "Bearer " + jwt.generateToken(createUser(), List.of("ROLE_USER"))))
                .andExpect(status().isNotFound());
        paymentServer.verify();
        callback(event(payment, user), true, 204);
        assertEquals("TASK", next("ege").path("state").asText());
    }

    @ParameterizedTest
    @MethodSource("adminWriteRequests")
    void realAdminWriteRoutesRejectNonAdminsAndAllowGodMode(String path, String payload, String operation) throws Exception {
        for (List<String> roles : List.of(List.of("ROLE_USER"), List.of("ROLE_CONUSER"),
                List.of("ROLE_USER", "ROLE_SWAGA_PAYMENT"))) {
            mvc.perform(post(path).header("Authorization", "Bearer " + jwt.generateToken(user, roles))
                            .contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(context.getBean(AdminServiceLink.class), context.getBean(TaskImportService.class),
                context.getBean(ImageImportService.class), context.getBean(FipiPipelineService.class));
        mvc.perform(post(path).header("Authorization", "Bearer " + jwt.generateToken(user, List.of("ROLE_GOD_MODE")))
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk());
        switch (operation) {
            case "reshu" -> verify(context.getBean(AdminServiceLink.class)).parseAndSaveAsync(List.of());
            case "tasks" -> verify(context.getBean(TaskImportService.class)).importTasksFromJson(List.of());
            case "images" -> verify(context.getBean(ImageImportService.class)).importImagesFromJson(List.of());
            case "load" -> verify(context.getBean(FipiPipelineService.class), timeout(3000)).loadAndSaveFipiTasks(10, "rus");
            case "classify" -> verify(context.getBean(FipiPipelineService.class), timeout(3000)).classifierAndSaveFipiTasks(50, "rus");
            case "solve" -> verify(context.getBean(FipiPipelineService.class), timeout(3000)).solveAndSaveFipiTasks(50, "8", "rus");
            default -> fail(operation);
        }
    }

    static Stream<Arguments> adminWriteRequests() {
        return Stream.of(
                Arguments.of("/api/admin/load-reshu", "{\"links\":[]}", "reshu"),
                Arguments.of("/api/admin/import/tasks/json", "[]", "tasks"),
                Arguments.of("/api/admin/import/images", "[]", "images"),
                Arguments.of("/api/pipeline/load-all?subject=rus", "{}", "load"),
                Arguments.of("/api/pipeline/classify-all?subject=rus", "{}", "classify"),
                Arguments.of("/api/pipeline/solve-type?type=8&subject=rus", "{}", "solve"));
    }

    private void exhaustFree() throws Exception {
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 8; i++) {
            JsonNode task = next("ege");
            assertEquals("TASK", task.path("state").asText());
            assertEquals(7 - i, task.path("remainingFree").asInt());
            assertTrue(ids.add(task.path("task").path("id").asText()));
        }
        JsonNode limit = next("ege");
        assertEquals("DAILY_COMPLETED", limit.path("state").asText());
        assertTrue(limit.get("task").isNull());
        assertEquals(0, limit.get("remainingFree").asInt());
        assertEquals(8, flowCount());
    }

    private UUID checkout() throws Exception {
        UUID payment = UUID.randomUUID();
        paymentServer.expect(requestTo("http://payment.test/payments"))
                .andExpect(method(HttpMethod.POST)).andExpect(header("Authorization", "Bearer " + SERVICE_TOKEN))
                .andExpect(header("Idempotency-Key", org.hamcrest.Matchers.not(org.hamcrest.Matchers.blankOrNullString())))
                .andExpect(content().json(json.writeValueAsString(Map.of("uid", user, "plan_id", 1))))
                .andRespond(withSuccess("{\"id\":\"" + payment + "\",\"status\":\"pending\","
                        + "\"confirmation_url\":\"https://checkout.example.test/pay\"}", MediaType.APPLICATION_JSON));
        String key = UUID.randomUUID().toString();
        JsonNode response = body(mvc.perform(authorized(post("/api/payments"))
                        .header("Idempotency-Key", key).param("userId", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"planId\":1}"))
                .andExpect(status().isOk()).andReturn());
        assertEquals(payment.toString(), response.path("id").asText());
        assertEquals("https://checkout.example.test/pay", response.path("confirmation_url").asText());
        PaymentCheckoutAttempt attempt = attempts.findByUserExternalIdAndPublicIdempotencyKey(user, key).orElseThrow();
        assertEquals(payment, attempt.getPaymentId());
        assertNotEquals(key, attempt.getServiceIdempotencyKey());
        assertTrue(entitlements.findByUserExternalId(user).isEmpty());
        return payment;
    }

    private byte[] event(UUID payment, String uid) throws Exception {
        return json.writeValueAsBytes(new PaymentSucceededCallback(UUID.randomUUID(), "payment.succeeded", payment,
                UUID.fromString(uid), 1L, "TEST_PRO", 30, Instant.now().truncatedTo(ChronoUnit.SECONDS)));
    }

    private void callback(byte[] event, boolean validSignature, int expectedStatus) throws Exception {
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(CALLBACK_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        mac.update(timestamp.getBytes(StandardCharsets.US_ASCII));
        mac.update((byte) '.');
        String signature = "v1=" + (validSignature ? HexFormat.of().formatHex(mac.doFinal(event)) : "0".repeat(64));
        String eventId = json.readTree(event).path("event_id").asText();
        mvc.perform(post(PaymentCallbackHmacFilter.PATH).servletPath(PaymentCallbackHmacFilter.PATH)
                        .contentType(MediaType.APPLICATION_JSON).content(event)
                        .header("X-Payment-Timestamp", timestamp).header("X-Payment-Signature", signature)
                        .header("Idempotency-Key", eventId).header("X-Payment-Event-ID", eventId))
                .andExpect(status().is(expectedStatus));
    }

    private String createUser() {
        String uid = UUID.randomUUID().toString();
        context.getBean(UserRepository.class).save(UserEntity.builder().externalId(uid)
                .username("journey-user").enabled(true).roles(List.of("ROLE_USER")).build());
        return uid;
    }

    private JsonNode next(String grade) throws Exception {
        return body(mvc.perform(authorized(post("/" + grade + "/tasks/flow/next")).param("subject", "rus"))
                .andExpect(status().isOk()).andReturn());
    }

    private long flowCount() {
        var day = CLOCK.instant().atZone(ZoneId.of("Europe/Moscow")).toLocalDate();
        LocalDateTime from = LocalDateTime.ofInstant(day.atStartOfDay(ZoneId.of("Europe/Moscow")).toInstant(), ZoneOffset.UTC);
        return solved.countFlowIssuedBetween(user, from, from.plusDays(1));
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }

    private static JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    static class JourneyClock extends Clock {
        Instant now = Instant.now();
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
        public Instant instant() { return now; }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableTransactionManagement(proxyTargetClass = true)
    @EnableJpaRepositories(basePackageClasses = SolvedTaskRepository.class,
            includeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {
                    SolvedTaskRepository.class, TaskRepository.class, UserRepository.class, AnalyticsRepository.class,
                    EntitlementRepository.class, PaymentCheckoutAttemptRepository.class, PaymentCallbackInboxRepository.class, AppEventRepository.class}))
    @Import({TaskController.class, TaskServiceImpl.class, TaskHistoryService.class, FlowProperties.class, FlowPolicy.class,
            StatsController.class, StatsServiceImpl.class, CheckController.class, CheckServiceImpl.class,
            AdminController.class, FipiController.class,
            PaymentController.class, PaymentCallbackController.class, PaymentServiceImpl.class, CheckoutAttempts.class,
            PaymentServiceClient.class, PaymentCallbackProcessor.class, EntitlementServiceImpl.class,
            SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class, JacksonConfig.class,
            CustomAccessDeniedHandler.class, CustomAuthenticationEntryPoint.class, GlobalExceptionHandler.class})
    static class WebConfig implements WebMvcConfigurer {
        @Autowired private ObjectMapper mapper;
        @Autowired private EntityManagerFactory emf;

        @Bean static DataSource dataSource() { return dataSource; }
        @Bean @Primary Clock journeyClock() { return CLOCK; }
        @Bean TaskIdCache taskIds() { return mock(TaskIdCache.class); }
        @Bean TaskExternalIdCache taskExternalIds() { return mock(TaskExternalIdCache.class); }
        @Bean AdminServiceLink adminService() { return mock(AdminServiceLink.class); }
        @Bean TaskExportService taskExport() { return mock(TaskExportService.class); }
        @Bean TaskImportService taskImport() { return mock(TaskImportService.class); }
        @Bean ImageExportService imageExport() { return mock(ImageExportService.class); }
        @Bean ImageImportService imageImport() { return mock(ImageImportService.class); }
        @Bean FipiPipelineService pipeline() { return mock(FipiPipelineService.class); }
        @Bean UserProgressCache bankCache() { return mock(UserProgressCache.class); }
        @Bean EntitlementCache entitlementCache() { return mock(EntitlementCache.class); }

        @Bean
        static SpringLiquibase liquibase(DataSource source) {
            SpringLiquibase liquibase = new SpringLiquibase();
            liquibase.setDataSource(source);
            liquibase.setDefaultSchema(schema);
            liquibase.setChangeLog("classpath:db/changelog/db.changelog-master.yaml");
            return liquibase;
        }

        @Bean
        @DependsOn("liquibase")
        static LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource source) {
            var factory = new LocalContainerEntityManagerFactoryBean();
            factory.setDataSource(source);
            factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            factory.setManagedTypes(PersistenceManagedTypes.of(AppEventEntity.class.getName(), UserEntity.class.getName(), TaskEntity.class.getName(),
                    ImageEntity.class.getName(), SolvedTaskEntity.class.getName(), EntitlementEntity.class.getName(),
                    PaymentCheckoutAttempt.class.getName(), PaymentCallbackInboxEntity.class.getName(),
                    VariantEntity.class.getName(), VariantAnswerEntity.class.getName(), VariantSubmissionEntity.class.getName()));
            factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "none", "hibernate.jdbc.time_zone", "UTC",
                    "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"));
            return factory;
        }

        @Bean JpaTransactionManager transactionManager(EntityManagerFactory factory) {
            return new JpaTransactionManager(factory);
        }

        @Bean
        RestClient paymentRestClient() {
            RestClient.Builder builder = RestClient.builder().baseUrl("http://payment.test")
                    .defaultHeader("Authorization", "Bearer " + SERVICE_TOKEN);
            paymentServer = MockRestServiceServer.bindTo(builder).build();
            return builder.build();
        }

        @Bean
        PaymentIntegrationProperties paymentIntegrationProperties() {
            return new PaymentIntegrationProperties(
                    new PaymentIntegrationProperties.Service(URI.create("http://payment.test"), SERVICE_TOKEN,
                            Duration.ofSeconds(1), Duration.ofSeconds(2)),
                    new PaymentIntegrationProperties.Callback(CALLBACK_SECRET, Duration.ofMinutes(5)));
        }

        @Override
        public void configureMessageConverters(List<HttpMessageConverter<?>> converters) {
            converters.add(new MappingJackson2HttpMessageConverter(mapper));
        }

        @Override
        public void addInterceptors(InterceptorRegistry registry) {
            var openEntityManager = new OpenEntityManagerInViewInterceptor();
            openEntityManager.setEntityManagerFactory(emf);
            registry.addWebRequestInterceptor(openEntityManager);
        }
    }
}