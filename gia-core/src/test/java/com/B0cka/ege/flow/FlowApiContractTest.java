package com.B0cka.ege.flow;

import com.B0cka.common.dto.FipiAnswerType;
import com.B0cka.common.dto.FipiImageDto;
import com.B0cka.common.dto.FipiImageKind;
import com.B0cka.ege.component.security.JwtAuthenticationFilter;
import com.B0cka.ege.component.security.JwtService;
import com.B0cka.ege.component.security.SecurityConfig;
import com.B0cka.ege.config.JacksonConfig;
import com.B0cka.ege.config.PaymentIntegrationProperties;
import com.B0cka.ege.controller.TaskController;
import com.B0cka.ege.dto.response.TaskDto;
import com.B0cka.ege.enums.FlowReason;
import com.B0cka.ege.ex.handler.CustomAccessDeniedHandler;
import com.B0cka.ege.ex.handler.CustomAuthenticationEntryPoint;
import com.B0cka.ege.ex.handler.GlobalExceptionHandler;
import com.B0cka.ege.service.TaskService;
import com.B0cka.ege.service.flow.FlowNextResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.net.URI;
import java.time.Duration;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.B0cka.ege.service.flow.FlowNextResult.State.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class FlowApiContractTest {

    private static final String USER = "flow-api-user";
    private static final String PATH = "/ege/tasks/flow/next";
    private static final byte[] TEST_KEY = new byte[32];

    private static AnnotationConfigWebApplicationContext context;
    private static MockMvc mvc;
    private static TaskService tasks;
    private static JwtService jwt;
    private static ObjectMapper json;

    @BeforeAll
    static void startMvc() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("flow-api-test", Map.of(
                "secret.key", Base64.getEncoder().encodeToString(TEST_KEY),
                "secret.expiration", "60000"
        )));
        context.register(WebConfig.class);
        context.refresh();

        tasks = context.getBean(TaskService.class);
        jwt = context.getBean(JwtService.class);
        json = context.getBean(ObjectMapper.class);

        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
    }

    @AfterAll
    static void stopMvc() {
        if (context != null) context.close();
        SecurityContextHolder.clearContext();
    }

    @BeforeEach
    void resetService() {
        reset(tasks);
    }

    @Test
    void taskResponseKeepsExistingTaskDtoAndPassesStrictSourceToService() throws Exception {
        TaskDto task = task();
        when(tasks.nextFlowTask(11L, "rus", "FIPI"))
                .thenReturn(new FlowNextResult(TASK, task, FlowReason.WEAK, 7));

        JsonNode response = body(mvc.perform(authorized(post(PATH)).param("subject", "rus").param("source", "FIPI"))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string("Cache-Control", "no-store")).andReturn());

        assertEquals(4, response.size());
        assertEquals("TASK", response.get("state").asText());
        assertEquals(json.readTree(json.writeValueAsBytes(task)), response.get("task"));
        assertEquals("WEAK", response.get("reason").asText());
        assertEquals(7, response.get("remainingFree").asInt());

        verify(tasks).nextFlowTask(11L, "rus", "FIPI");
        verifyNoMoreInteractions(tasks);
    }

    @ParameterizedTest
    @EnumSource(value = FlowNextResult.State.class, names = {"DAILY_COMPLETED", "NO_TASKS_AVAILABLE"})
    void productStatesAreHttp200WithExplicitNullTask(FlowNextResult.State state) throws Exception {
        int remaining = state == DAILY_COMPLETED ? 0 : 5;
        when(tasks.nextFlowTask(11L, "rus", null))
                .thenReturn(new FlowNextResult(state, null, null, remaining));

        JsonNode response = body(mvc.perform(authorized(post(PATH)).param("subject", "rus"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store")).andReturn());

        assertEquals(4, response.size());
        assertEquals(state.name(), response.get("state").asText());
        assertTrue(response.get("task").isNull());
        assertTrue(response.get("reason").isNull());
        assertEquals(remaining, response.get("remainingFree").asInt());
    }

    @Test
    void proUsesNullRemainingFreeWithoutRequiringPremiumJwtRole() throws Exception {
        when(tasks.nextFlowTask(11L, "rus", null))
                .thenReturn(new FlowNextResult(TASK, task(), FlowReason.REVIEW, null));

        JsonNode response = body(mvc.perform(authorized(post(PATH)).param("subject", "rus"))
                .andExpect(status().isOk()).andReturn());

        assertEquals("TASK", response.get("state").asText());
        assertTrue(response.has("remainingFree"));
        assertTrue(response.get("remainingFree").isNull());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_USER", "ROLE_CONUSER", "ROLE_GOD_MODE"})
    void existingBankRolesCanUseEgeAndOgeFlow(String role) throws Exception {
        for (String grade : List.of("ege", "oge")) {
            long numericGrade = grade.equals("ege") ? 11L : 9L;
            when(tasks.nextFlowTask(numericGrade, "rus", null))
                    .thenReturn(new FlowNextResult(DAILY_COMPLETED, null, null, 0));

            mvc.perform(post("/" + grade + "/tasks/flow/next").param("subject", "rus")
                            .header("Authorization", "Bearer " + jwt.generateToken(USER, List.of(role))))
                    .andExpect(status().isOk());

            verify(tasks).nextFlowTask(numericGrade, "rus", null);
        }
    }

    @Test
    void callerCannotSupplyAnotherUserOrRequestABatch() throws Exception {
        when(tasks.nextFlowTask(11L, "rus", null)).thenAnswer(call -> {
            assertEquals(USER, SecurityContextHolder.getContext().getAuthentication().getPrincipal());
            return new FlowNextResult(TASK, task(), FlowReason.EXPLORE, 7);
        });

        mvc.perform(authorized(post(PATH)).param("subject", "rus")
                        .param("userId", "someone-else").param("count", "99").param("type", "27"))
                .andExpect(status().isOk());

        verify(tasks).nextFlowTask(11L, "rus", null);
        verifyNoMoreInteractions(tasks);
    }

    @Test
    void repeatedPostsEachCallTheExistingServiceOnce() throws Exception {
        when(tasks.nextFlowTask(11L, "rus", null))
                .thenReturn(new FlowNextResult(TASK, task(), FlowReason.NORMAL, 7),
                        new FlowNextResult(TASK, task(), FlowReason.WEAK, 6));

        for (int remaining : List.of(7, 6)) {
            JsonNode response = body(mvc.perform(authorized(post(PATH)).param("subject", "rus"))
                    .andExpect(status().isOk()).andReturn());
            assertEquals(remaining, response.get("remainingFree").asInt());
        }

        verify(tasks, times(2)).nextFlowTask(11L, "rus", null);
    }

    @Test
    void missingSubjectReturnsBadRequestWithoutCallingService() throws Exception {
        mvc.perform(authorized(post(PATH))).andExpect(status().isBadRequest());
        verifyNoInteractions(tasks);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   "})
    void blankSubjectReturnsBadRequest(String subject) throws Exception {
        mvc.perform(authorized(post(PATH)).param("subject", subject)).andExpect(status().isBadRequest());
        verifyNoInteractions(tasks);
    }

    @Test
    void unknownGradeReturnsNotFound() throws Exception {
        mvc.perform(authorized(post("/unknown/tasks/flow/next")).param("subject", "rus"))
                .andExpect(status().isNotFound());
        verifyNoInteractions(tasks);
    }

    @Test
    void anonymousInvalidAndExpiredTokensCannotIssueTasks() throws Exception {
        mvc.perform(post(PATH).param("subject", "rus")).andExpect(status().isUnauthorized());

        mvc.perform(post(PATH).param("subject", "rus").header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());

        String expired = Jwts.builder().setSubject(USER).claim("roles", List.of("ROLE_USER"))
                .setExpiration(new Date(System.currentTimeMillis() - 60000))
                .signWith(Keys.hmacShaKeyFor(TEST_KEY), SignatureAlgorithm.HS256).compact();

        mvc.perform(post(PATH).param("subject", "rus").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(tasks);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_AUDITOR", "ROLE_SWAGA_PAYMENT", "INTERNAL_PAYMENT"})
    void otherAuthoritiesDoNotGrantFlowAccess(String authority) throws Exception {
        mvc.perform(post(PATH).param("subject", "rus")
                        .header("Authorization", "Bearer " + jwt.generateToken(USER, List.of(authority))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(tasks);
    }

    @ParameterizedTest
    @MethodSource("readMethods")
    void getAndHeadDoNotConsumeIssuances(HttpMethod method) throws Exception {
        mvc.perform(authorized(request(method, PATH)).param("subject", "rus"))
                .andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(tasks);
    }

    static Stream<HttpMethod> readMethods() {
        return Stream.of(HttpMethod.GET, HttpMethod.HEAD);
    }

    @Test
    void bankListAndSingleTaskContractsRemainUnchanged() throws Exception {
        TaskDto task = task();
        when(tasks.generateUniqueVariantByGradeAndTypeAndSubject(11L, "8", 1, "rus", "FIPI"))
                .thenReturn(List.of(task));
        when(tasks.getTaskByExternalIdAndGradeAndSubject("external-42", 11L, "rus", "FIPI")).thenReturn(task);

        JsonNode list = body(mvc.perform(authorized(get("/ege/tasks/8/1/rus")).param("source", "FIPI"))
                .andExpect(status().isOk()).andReturn());
        assertTrue(list.isArray());
        assertEquals(json.readTree(json.writeValueAsBytes(List.of(task))), list);

        JsonNode single = body(mvc.perform(authorized(get("/ege/task/external-42/rus")).param("source", "FIPI"))
                .andExpect(status().isOk()).andReturn());
        assertEquals(json.readTree(json.writeValueAsBytes(task)), single);

        verify(tasks, never()).nextFlowTask(anyLong(), anyString(), any());
    }

    @Test
    void realServiceFailureRemainsAnHttpError() throws Exception {
        when(tasks.nextFlowTask(11L, "rus", null)).thenThrow(new DataAccessResourceFailureException("offline"));

        JsonNode error = body(mvc.perform(authorized(post(PATH)).param("subject", "rus"))
                .andExpect(status().isServiceUnavailable()).andReturn());

        assertFalse(error.has("state"));
        assertEquals(503, error.get("status").asInt());
    }

    private static MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + jwt.generateToken(USER, List.of("ROLE_USER")));
    }

    private static JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    private static TaskDto task() {
        return TaskDto.builder().grade(11L).subjectTag("rus").id("external-42").type("8")
                .wording("Формулировка").text("Текст").questions("Вопрос").answer("1")
                .questionHtml("<p>Question</p>").solutionHtml("<p>Solution</p>").source("FIPI")
                .answerType(FipiAnswerType.SHORT_ANSWER).images(List.of(FipiImageDto.builder()
                        .kind(FipiImageKind.FIGURE).position(0).url("https://example.test/image.png").build()))
                .build();
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({TaskController.class, SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class,
            JacksonConfig.class, CustomAccessDeniedHandler.class, CustomAuthenticationEntryPoint.class,
            GlobalExceptionHandler.class})
    static class WebConfig implements WebMvcConfigurer {
        @Autowired private ObjectMapper mapper;

        @Bean
        TaskService taskService() {
            return mock(TaskService.class);
        }

        @Bean
        PaymentIntegrationProperties paymentIntegrationProperties() {
            return new PaymentIntegrationProperties(
                    new PaymentIntegrationProperties.Service(URI.create("http://localhost"),
                            "test-service-token-00000000000000000000", Duration.ofSeconds(1), Duration.ofSeconds(2)),
                    new PaymentIntegrationProperties.Callback(
                            "test-callback-secret-000000000000000000", Duration.ofMinutes(5)));
        }

        @Override
        public void configureMessageConverters(List<HttpMessageConverter<?>> converters) {
            converters.add(new MappingJackson2HttpMessageConverter(mapper));
        }
    }
}