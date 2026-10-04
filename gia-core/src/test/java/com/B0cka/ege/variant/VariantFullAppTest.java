package com.B0cka.ege.variant;

import com.B0cka.ege.component.security.JwtService;
import com.B0cka.ege.dto.request.variant.*;
import com.B0cka.ege.dto.response.*;
import com.B0cka.ege.entity.*;
import com.B0cka.ege.enums.AuthProvider;
import com.B0cka.ege.repository.*;
import db.PostgresContainerHolder;
import db.RedisContainerHolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ImportTestcontainers({PostgresContainerHolder.class, RedisContainerHolder.class})
@DisplayName("Варианты — полные интеграционные тесты")
public class VariantFullAppTest {

    @Autowired private WebTestClient webTestClient;
    @Autowired private JwtService jwtService;
    @Autowired private TaskRepository taskRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private VariantRepository variantRepository;
    @Autowired private VariantSubmissionRepository variantSubmissionRepository;
    @Autowired private VariantAnswerRepository variantAnswerRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private RedisTemplate<String, Long> redisTemplate;

    private static final String USER_ID = "variant-test-user";
    private static final Long GRADE = 11L;
    private static final String SUBJECT = "rus";
    private static final String SOURCE = "TEST";

    private String token;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        seed();
        token = jwtService.generateToken(USER_ID, List.of("ROLE_USER"));
    }

    private void cleanDatabase() {
        jdbcTemplate.execute("DELETE FROM variant_answers");
        jdbcTemplate.execute("DELETE FROM variant_submissions");
        jdbcTemplate.execute("DELETE FROM variant_tasks");
        jdbcTemplate.execute("DELETE FROM variants");
        jdbcTemplate.execute("DELETE FROM solved_tasks");
        jdbcTemplate.execute("DELETE FROM task_images");
        jdbcTemplate.execute("DELETE FROM ege_tasks");
        jdbcTemplate.execute("DELETE FROM user_roles");
        jdbcTemplate.execute("DELETE FROM users");
        // чистим кэши
        if (redisTemplate.getConnectionFactory() != null) {
            var keys = redisTemplate.keys("ege:*");
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        }
    }

    // ==================== Полный цикл ====================

    @Test
    @DisplayName("Полный цикл: генерация → получение → отправка → результат → история")
    void fullCycle() {
        // 1. Генерация варианта
        VariantGenerateRequestDto genRequest = generateRequest(
                new TaskReq("8", 2)
        );

        VariantResponseDto generated = webTestClient.post()
                .uri("/variant/generate")
                .header("Authorization", "Bearer " + token)
                .bodyValue(genRequest)
                .exchange()
                .expectStatus().isOk()
                .expectBody(VariantResponseDto.class)
                .returnResult()
                .getResponseBody();

        assertThat(generated).isNotNull();
        assertThat(generated.getId()).isNotNull();
        assertThat(generated.getTaskDtos()).hasSize(2);

        Long variantId = generated.getId();

        // 2. Получение варианта по id
        VariantResponseDto fetched = webTestClient.get()
                .uri("/variant/{variantId}", variantId)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody(VariantResponseDto.class)
                .returnResult()
                .getResponseBody();

        assertThat(fetched).isNotNull();
        assertThat(fetched.getId()).isEqualTo(variantId);
        assertThat(fetched.getTaskDtos()).hasSize(2);

        // 3. Отправка ответов: один правильный, один неправильный
        String ext1 = generated.getTaskDtos().get(0).getId();
        String ext2 = generated.getTaskDtos().get(1).getId();

        // v-ext-1 имеет ответ "42", v-ext-2 — "100"
        String answer1 = "v-ext-1".equals(ext1) ? "42" : "100";
        String answer2 = "v-ext-2".equals(ext2) ? "99" : "99"; // неправильный

        VariantSubmitRequestDto submitRequest = new VariantSubmitRequestDto();
        submitRequest.setVariantId(variantId);
        submitRequest.setTasks(List.of(
                submitTask(ext1, answer1),
                submitTask(ext2, answer2)
        ));

        VariantResultDto result = webTestClient.post()
                .uri("/variant/submit")
                .header("Authorization", "Bearer " + token)
                .bodyValue(submitRequest)
                .exchange()
                .expectStatus().isOk()
                .expectBody(VariantResultDto.class)
                .returnResult()
                .getResponseBody();

        assertThat(result).isNotNull();
        assertThat(result.getVariantId()).isEqualTo(variantId);
        assertThat(result.getSubmissionId()).isNotNull();
        assertThat(result.getTotal()).isEqualTo(2);
        assertThat(result.getCorrect()).isEqualTo(1);
        assertThat(result.getWrong()).isEqualTo(1);

        // 4. Получение результата по submissionId
        VariantResultDto fetchedResult = webTestClient.get()
                .uri("/variant/submission/{submissionId}", result.getSubmissionId())
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody(VariantResultDto.class)
                .returnResult()
                .getResponseBody();

        assertThat(fetchedResult).isNotNull();
        assertThat(fetchedResult.getVariantId()).isEqualTo(variantId);
        assertThat(fetchedResult.getTotal()).isEqualTo(2);
        assertThat(fetchedResult.getCorrect()).isEqualTo(1);
        assertThat(fetchedResult.getWrong()).isEqualTo(1);
        assertThat(fetchedResult.getTasks()).hasSize(2);

        // 5. История содержит отправку
        List<VariantHistoryItemDto> history = webTestClient.get()
                .uri("/variant/history?grade={grade}&subject={subject}&hours=24", GRADE, SUBJECT)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(VariantHistoryItemDto.class)
                .returnResult()
                .getResponseBody();

        assertThat(history).hasSize(1);
        VariantHistoryItemDto item = history.get(0);
        assertThat(item.getVariantId()).isEqualTo(variantId);
        assertThat(item.getTotal()).isEqualTo(2);
        assertThat(item.getCorrect()).isEqualTo(1);
        assertThat(item.getWrong()).isEqualTo(1);
        assertThat(item.getGrade()).isEqualTo(GRADE);
        assertThat(item.getSubject()).isEqualTo(SUBJECT);
    }

    // ==================== Нормализация ответов ====================

    @Test
    @DisplayName("Нормализация ответов: пробелы и регистр не влияют на результат")
    void answerNormalization() {
        VariantGenerateRequestDto genRequest = generateRequest(new TaskReq("8", 1));

        VariantResponseDto generated = webTestClient.post()
                .uri("/variant/generate")
                .header("Authorization", "Bearer " + token)
                .bodyValue(genRequest)
                .exchange()
                .expectStatus().isOk()
                .expectBody(VariantResponseDto.class)
                .returnResult()
                .getResponseBody();

        assertThat(generated).isNotNull();
        String extId = generated.getTaskDtos().get(0).getId();

        // Берём правильный ответ из БД
        String correctAnswer = taskRepository
                .findByExternalIdAndGradeAndSubjectAndSource(extId, GRADE, SUBJECT, SOURCE)
                .orElseThrow()
                .getAnswer();

        VariantSubmitRequestDto submitRequest = new VariantSubmitRequestDto();
        submitRequest.setVariantId(generated.getId());
        submitRequest.setTasks(List.of(
                submitTask(extId, " " + correctAnswer.toLowerCase() + " ")
        ));

        VariantResultDto result = webTestClient.post()
                .uri("/variant/submit")
                .header("Authorization", "Bearer " + token)
                .bodyValue(submitRequest)
                .exchange()
                .expectStatus().isOk()
                .expectBody(VariantResultDto.class)
                .returnResult()
                .getResponseBody();

        assertThat(result).isNotNull();
        assertThat(result.getCorrect()).isEqualTo(1);
        assertThat(result.getWrong()).isZero();
    }

    // ==================== Дедупликация ====================

    @Test
    @DisplayName("Дедупликация: пересекающиеся запросы одного типа не дублируют задачи")
    void deduplication() {
        // В БД 2 задачи типа "8". Запрашиваем тип "8" дважды с разным count.
        VariantGenerateRequestDto genRequest = generateRequest(
                new TaskReq("8", 2),
                new TaskReq("8", 1)
        );

        VariantResponseDto generated = webTestClient.post()
                .uri("/variant/generate")
                .header("Authorization", "Bearer " + token)
                .bodyValue(genRequest)
                .exchange()
                .expectStatus().isOk()
                .expectBody(VariantResponseDto.class)
                .returnResult()
                .getResponseBody();

        assertThat(generated).isNotNull();
        // После дедупликации должно остаться ровно 2 уникальные задачи
        assertThat(generated.getTaskDtos()).hasSize(2);
        assertThat(generated.getTaskDtos())
                .extracting(TaskDto::getId)
                .doesNotHaveDuplicates();
    }

    // ==================== Авторизация и ошибки ====================

    @Test
    @DisplayName("Без токена — 401 на все эндпоинты")
    void withoutToken_returns401() {
        webTestClient.post()
                .uri("/variant/generate")
                .bodyValue(generateRequest(new TaskReq("8", 1)))
                .exchange()
                .expectStatus().isUnauthorized();

        webTestClient.get()
                .uri("/variant/{variantId}", 1L)
                .exchange()
                .expectStatus().isUnauthorized();

        webTestClient.get()
                .uri("/variant/history?grade={grade}&subject={subject}", GRADE, SUBJECT)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    @DisplayName("Несуществующий вариант — 404")
    void nonExistentVariant_returns404() {
        webTestClient.get()
                .uri("/variant/{variantId}", 99999L)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    @DisplayName("Несуществующая отправка — 404")
    void nonExistentSubmission_returns404() {
        webTestClient.get()
                .uri("/variant/submission/{submissionId}", 99999L)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    @DisplayName("Отправка несуществующего варианта — 404")
    void submitNonExistentVariant_returns404() {
        VariantSubmitRequestDto request = new VariantSubmitRequestDto();
        request.setVariantId(99999L);
        request.setTasks(List.of());

        webTestClient.post()
                .uri("/variant/submit")
                .header("Authorization", "Bearer " + token)
                .bodyValue(request)
                .exchange()
                .expectStatus().isNotFound();
    }

    // ==================== История: фильтры ====================

    @Test
    @DisplayName("История: фильтрация по subject")
    void history_filterBySubject() {
        createSubmissionWithSubject("rus", LocalDateTime.now().minusHours(1));
        createSubmissionWithSubject("math", LocalDateTime.now().minusHours(1));

        List<VariantHistoryItemDto> history = webTestClient.get()
                .uri("/variant/history?grade={grade}&subject=rus&hours=24", GRADE)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(VariantHistoryItemDto.class)
                .returnResult()
                .getResponseBody();

        assertThat(history).hasSize(1);
        assertThat(history.get(0).getSubject()).isEqualTo("rus");
    }

    @Test
    @DisplayName("История: фильтрация по времени")
    void history_filterByTime() {
        VariantEntity variant = variantRepository.save(VariantEntity.builder()
                .grade(GRADE).subject(SUBJECT).build());

        // Старая отправка — 50 часов назад
        VariantSubmissionEntity oldSub = variantSubmissionRepository.save(
                VariantSubmissionEntity.builder()
                        .variantId(variant.getId()).userId(USER_ID)
                        .submittedAt(LocalDateTime.now().minusHours(50))
                        .build());
        variantAnswerRepository.save(VariantAnswerEntity.builder()
                .submissionId(oldSub.getId()).externalId("old").correct(true).build());

        // Новая отправка — 1 час назад
        VariantSubmissionEntity newSub = variantSubmissionRepository.save(
                VariantSubmissionEntity.builder()
                        .variantId(variant.getId()).userId(USER_ID)
                        .submittedAt(LocalDateTime.now().minusHours(1))
                        .build());
        variantAnswerRepository.save(VariantAnswerEntity.builder()
                .submissionId(newSub.getId()).externalId("new").correct(false).build());

        // hours=24 -> только новая отправка
        List<VariantHistoryItemDto> history24 = webTestClient.get()
                .uri("/variant/history?grade={grade}&subject={subject}&hours=24", GRADE, SUBJECT)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(VariantHistoryItemDto.class)
                .returnResult()
                .getResponseBody();

        assertThat(history24).hasSize(1);
        assertThat(history24.get(0).getSubmissionId()).isEqualTo(newSub.getId());

        // hours=100 -> обе отправки
        List<VariantHistoryItemDto> history100 = webTestClient.get()
                .uri("/variant/history?grade={grade}&subject={subject}&hours=100", GRADE, SUBJECT)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(VariantHistoryItemDto.class)
                .returnResult()
                .getResponseBody();

        assertThat(history100).hasSize(2);
    }

    @Test
    @DisplayName("История: пустая — возвращается пустой список")
    void history_empty() {
        List<VariantHistoryItemDto> history = webTestClient.get()
                .uri("/variant/history?grade={grade}&subject={subject}&hours=24", GRADE, SUBJECT)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(VariantHistoryItemDto.class)
                .returnResult()
                .getResponseBody();

        assertThat(history).isEmpty();
    }

    // ==================== helpers ====================

    private void seed() {
        userRepository.save(UserEntity.builder()
                .externalId(USER_ID)
                .username("variant-user")
                .authProvider(AuthProvider.LOCAL)
                .enabled(true)
                .roles(List.of("ROLE_USER"))
                .build());

        taskRepository.save(TaskEntity.builder()
                .grade(GRADE).subject(SUBJECT).externalId("v-ext-1")
                .formulation("Задача 1").taskText("Текст")
                .answer("42").taskType("8").source(SOURCE)
                .build());

        taskRepository.save(TaskEntity.builder()
                .grade(GRADE).subject(SUBJECT).externalId("v-ext-2")
                .formulation("Задача 2").taskText("Текст")
                .answer("100").taskType("8").source(SOURCE)
                .build());

        taskRepository.save(TaskEntity.builder()
                .grade(GRADE).subject(SUBJECT).externalId("v-ext-3")
                .formulation("Задача 3").taskText("Текст")
                .answer("7").taskType("12").source(SOURCE)
                .build());
    }

    private void createSubmissionWithSubject(String subject, LocalDateTime submittedAt) {
        VariantEntity variant = variantRepository.save(VariantEntity.builder()
                .grade(GRADE).subject(subject).build());
        VariantSubmissionEntity sub = variantSubmissionRepository.save(
                VariantSubmissionEntity.builder()
                        .variantId(variant.getId()).userId(USER_ID)
                        .submittedAt(submittedAt)
                        .build());
        variantAnswerRepository.save(VariantAnswerEntity.builder()
                .submissionId(sub.getId()).externalId("x").correct(true).build());
    }

    private VariantGenerateRequestDto generateRequest(TaskReq... taskReqs) {
        VariantGenerateRequestDto request = new VariantGenerateRequestDto();
        request.setGrade(GRADE);
        request.setSubject(SUBJECT);
        request.setSource(SOURCE);
        List<VariantTaskRequestDto> tasks = new ArrayList<>();
        for (TaskReq tr : taskReqs) {
            VariantTaskRequestDto t = new VariantTaskRequestDto();
            t.setTaskType(tr.type());
            t.setCount(tr.count());
            tasks.add(t);
        }
        request.setTasks(tasks);
        return request;
    }

    private VariantTaskSubmitDto submitTask(String externalId, String userAnswer) {
        VariantTaskSubmitDto dto = new VariantTaskSubmitDto();
        dto.setExternalId(externalId);
        dto.setUserAnswer(userAnswer);
        return dto;
    }

    private record TaskReq(String type, int count) {}
}