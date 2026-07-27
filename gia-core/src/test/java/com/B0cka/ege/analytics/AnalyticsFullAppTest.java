package com.B0cka.ege.analytics;

import com.B0cka.ege.component.security.JwtService;
import com.B0cka.ege.dto.response.analytics.ForgettingDto;
import com.B0cka.ege.dto.response.analytics.MasteringDto;
import com.B0cka.ege.dto.response.analytics.ProgressDto;
import com.B0cka.ege.dto.response.analytics.TaskDtoForAnal;
import com.B0cka.ege.entity.SolvedTaskEntity;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.entity.VariantAnswerEntity;
import com.B0cka.ege.entity.VariantEntity;
import com.B0cka.ege.entity.VariantSubmissionEntity;
import com.B0cka.ege.enums.ActivityEnum;
import com.B0cka.ege.repository.SolvedTaskRepository;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.repository.VariantAnswerRepository;
import com.B0cka.ege.repository.VariantRepository;
import com.B0cka.ege.repository.VariantSubmissionRepository;
import db.PostgresContainerHolder;
import db.RedisContainerHolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ImportTestcontainers({PostgresContainerHolder.class, RedisContainerHolder.class})
class AnalyticsFullAppTest {

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private SolvedTaskRepository solvedTaskRepository;

    @Autowired
    private VariantRepository variantRepository;

    @Autowired
    private VariantSubmissionRepository variantSubmissionRepository;

    @Autowired
    private VariantAnswerRepository variantAnswerRepository;

    private static final String USER_ID = "full-test-user";
    private static final Long GRADE = 11L;
    private static final String SUBJECT = "rus";

    private String token;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        token = jwtService.generateToken(USER_ID, List.of("ROLE_USER"));
        seed();
    }

    private void cleanDatabase() {

        jdbcTemplate.execute("DELETE FROM variant_answers");
        jdbcTemplate.execute("DELETE FROM variant_submissions");
        jdbcTemplate.execute("DELETE FROM variant_tasks");
        jdbcTemplate.execute("DELETE FROM variants");
        jdbcTemplate.execute("DELETE FROM solved_tasks");
        jdbcTemplate.execute("DELETE FROM ege_tasks");
    }

    // ==================== ТЕСТЫ ====================

    @Test
    @DisplayName("GET /api/analytics/weaknesses — полный путь")
    void weaknesses_full_path() {
        webTestClient.get()
                .uri("/api/analytics/weaknesses?grade={grade}&subject={subject}", GRADE, SUBJECT)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(TaskDtoForAnal.class)
                .value(list -> {
                    assert list.size() == 5;
                    assert list.get(0).getType().equals("8");
                    assert list.get(1).getType().equals("13");
                });
    }

    @Test
    @DisplayName("GET /api/analytics/forgetting — полный путь")
    void forgetting_full_path() {
        webTestClient.get()
                .uri("/api/analytics/forgetting?grade={grade}&subject={subject}", GRADE, SUBJECT)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(ForgettingDto.class)
                .value(list -> {

                    assertThat(list).hasSize(5);

                    assertThat(list.get(0).getType()).isEqualTo("13");
                    assertThat(list.get(0).getDaysSinceLastPractice()).isEqualTo(40);
                    assertThat(list.get(0).getBaseAccuracy()).isEqualTo(0.4f);

                    assertThat(list.get(4).getType()).isEqualTo("12");
                    assertThat(list.get(4).getDaysSinceLastPractice()).isEqualTo(3);
                    assertThat(list.get(4).getBaseAccuracy()).isEqualTo(1.0f);
                });
    }

    @Test
    @DisplayName("GET /api/analytics/progress — полный путь")
    void progress_full_path() {
        webTestClient.get()
                .uri("/api/analytics/progress?grade={grade}&subject={subject}", GRADE, SUBJECT)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody(ProgressDto.class)
                .value(progress -> {

                    assertThat(progress.getAllSolvedTasks()).isEqualTo(31L);
                    assertThat(progress.getSolvedLastNDays()).isEqualTo(26L);

                    assertThat(progress.getCurrentStreak()).isEqualTo(4L);

                    Map<LocalDate, ActivityEnum> activity = progress.getActivityMap();
                    assertThat(activity).isNotNull();
                    assertThat(activity).hasSize(7);

                    LocalDate today = LocalDate.now();

                    assertThat(activity.get(today)).isEqualTo(ActivityEnum.WARM);

                    assertThat(activity.get(today.minusDays(2))).isEqualTo(ActivityEnum.WARM);

                    assertThat(activity.get(today.minusDays(10))).isEqualTo(ActivityEnum.WARM);

                    assertThat(activity.containsKey(today.minusDays(40))).isFalse();

                    MasteringDto mastering = progress.getMasteringDto();
                    assertThat(mastering).isNotNull();
                    assertThat(mastering.getAllTasksCount()).isEqualTo(27L);
                    assertThat(mastering.getMasteringTasksCount()).isEqualTo(1L);

                    assertThat(mastering.getMasteringByType()).containsKey("12");
                    assertThat(mastering.getMasteringByType()).doesNotContainKey("8");
                    assertThat(mastering.getMasteringByType()).doesNotContainKey("9");
                    assertThat(mastering.getMasteringByType()).doesNotContainKey("13");
                });
    }

    @Test
    @DisplayName("GET /api/analytics/weaknesses — без токена → 401")
    void weaknesses_without_token_returns_401() {
        webTestClient.get()
                .uri("/api/analytics/weaknesses?grade={grade}&subject={subject}", GRADE, SUBJECT)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    // ==================== SEED ====================

    private void seed() {
        LocalDateTime now = LocalDateTime.now();

        TaskEntity weakTask = saveTask("8", "Синтаксические нормы");
        saveSolvedAttempts(weakTask, 5, 1, now.minusDays(10));

        TaskEntity strongTask = saveTask("9", "Правописание корней");
        saveSolvedAttempts(strongTask, 5, 4, now.minusDays(5));

        TaskEntity fewTask = saveTask("10", "Правописание приставок");
        saveSolvedAttempts(fewTask, 3, 3, now.minusDays(2));

        TaskEntity variantTask = saveTask("11", "Правописание суффиксов");
        saveVariantAttempts(variantTask, 5, 3, now.minusDays(7));

        TaskEntity masteredTask = saveTask("12", "Правописание окончаний");
        saveSolvedAttempts(masteredTask, 5, 5, now.minusDays(3));

        TaskEntity oldTask = saveTask("13", "Правописание НЕ и НИ");
        saveSolvedAttempts(oldTask, 5, 2, now.minusDays(40));

        TaskEntity streakTask = saveTask("14", "Слитное и раздельное написание");
        saveSolved(streakTask, true, now);
        saveSolved(streakTask, true, now.minusDays(1));
        saveSolved(streakTask, true, now.minusDays(2));
    }

    private TaskEntity saveTask(String taskType, String formulation) {
        return taskRepository.save(
                TaskEntity.builder()
                        .grade(GRADE)
                        .subject(SUBJECT)
                        .externalId(UUID.randomUUID().toString())
                        .questionHtml("")
                        .formulation(formulation)
                        .taskText("Тестовый текст")
                        .questions("Тестовые вопросы")
                        .answer("1")
                        .taskType(taskType)
                        .solutionHtml("Решение")
                        .source("TEST")
                        .build()
        );
    }

    private void saveSolvedAttempts(TaskEntity task, int total, int correct, LocalDateTime base) {
        for (int i = 0; i < total; i++) {
            saveSolved(task, i < correct, base.minusMinutes(i));
        }
    }

    private void saveSolved(TaskEntity task, boolean correct, LocalDateTime at) {
        solvedTaskRepository.save(
                SolvedTaskEntity.builder()
                        .userId(USER_ID)
                        .taskId(task.getId())
                        .externalId(task.getExternalId())
                        .userAnswer("1")
                        .myself(true)
                        .correct(correct)
                        .answeredAt(at)
                        .build()
        );
    }

    private void saveVariantAttempts(TaskEntity task, int total, int correct, LocalDateTime base) {
        VariantEntity variant = variantRepository.save(
                VariantEntity.builder()
                        .grade(GRADE)
                        .subject(SUBJECT)
                        .build()
        );

        for (int i = 0; i < total; i++) {
            VariantSubmissionEntity submission = variantSubmissionRepository.save(
                    VariantSubmissionEntity.builder()
                            .variantId(variant.getId())
                            .userId(USER_ID)
                            .submittedAt(base.minusMinutes(i))
                            .build()
            );

            variantAnswerRepository.save(
                    VariantAnswerEntity.builder()
                            .taskId(task.getId())
                            .submissionId(submission.getId())
                            .externalId(task.getExternalId())
                            .correct(i < correct)
                            .userAnswer("1")
                            .build()
            );
        }
    }
}