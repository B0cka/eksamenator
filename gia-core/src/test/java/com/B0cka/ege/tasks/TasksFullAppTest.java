package com.B0cka.ege.tasks;

import com.B0cka.ege.component.cache.UserProgressCache;
import com.B0cka.ege.component.security.JwtService;
import com.B0cka.ege.dto.response.TaskDto;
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
public class TasksFullAppTest {

    @Autowired private WebTestClient webTestClient;
    @Autowired private JwtService jwtService;
    @Autowired private TaskRepository taskRepository;
    @Autowired private SolvedTaskRepository solvedTaskRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private UserProgressCache userProgressCache;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired
    private RedisTemplate<String, Long> redisTemplate;

    private static final String USER_ID = "full-test-user";
    private static final Long GRADE = 11L;
    private static final String SUBJECT = "rus";
    private static final String SOURCE = "TEST";

    private String token;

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
        jdbcTemplate.execute("DELETE FROM user_roles");
        jdbcTemplate.execute("DELETE FROM users");
        redisTemplate.delete(redisTemplate.keys("ege:*"));
    }

    @Test
    @DisplayName("BUG FIX: все задачи выданы → clearSolved не падает и DELETE реально выполняется")
    void task_bug_fix() {
        assertThat(solvedTaskRepository
                .findIssuedTaskIdsByUserIdAndGradeAndSubject(USER_ID, GRADE, SUBJECT))
                .hasSize(5);

        webTestClient.get()
                .uri("/ege/tasks/{type}/{count}/{subject}?source={source}",
                        "8", 1, SUBJECT, SOURCE)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(TaskDto.class)
                .value(list -> {
                    assertThat(list).hasSize(1);
                    assertThat(list.getFirst().getType()).isEqualTo("8");
                });

        assertThat(solvedTaskRepository
                .findIssuedTaskIdsByUserIdAndGradeAndSubject(USER_ID, GRADE, SUBJECT))
                .as("clearSolved должен был удалить все 5 выданных задач, " +
                        "а saveHistoryAsync записать 1 новую")
                .hasSize(1);
    }

    @Test
    @DisplayName("OGE: выдача задач для 9 класса")
    void oge_tasks_endpoint() {
        taskRepository.save(
                TaskEntity.builder()
                        .grade(9L)
                        .subject(SUBJECT)
                        .externalId("oge-ext-1")
                        .formulation("ОГЭ Задание 1")
                        .taskText("Текст")
                        .answer("1")
                        .taskType("5")
                        .source("TEST")
                        .build()
        );

        webTestClient.get()
                .uri("/oge/tasks/{type}/{count}/{subject}?source={source}",
                        "5", 1, SUBJECT, SOURCE)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(TaskDto.class)
                .value(list -> {
                    assertThat(list).hasSize(1);
                    assertThat(list.get(0).getType()).isEqualTo("5");
                    assertThat(list.get(0).getGrade()).isEqualTo(9L);
                });
    }

    @Test
    @DisplayName("Получение конкретной задачи по externalId")
    void get_task_by_id() {
        taskRepository.save(
                TaskEntity.builder()
                        .grade(GRADE)
                        .subject(SUBJECT)
                        .externalId("specific-ext-id")
                        .formulation("Конкретное задание")
                        .taskText("Текст")
                        .answer("42")
                        .taskType("8")
                        .source("TEST")
                        .build()
        );

        webTestClient.get()
                .uri("/ege/task/{taskId}/{subject}?source={source}",
                        "specific-ext-id", SUBJECT, SOURCE)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBody(TaskDto.class)
                .value(dto -> {
                    assertThat(dto.getId()).isEqualTo("specific-ext-id");
                    assertThat(dto.getWording()).isEqualTo("Конкретное задание");
                });
    }

    @Test
    @DisplayName("Запрос без токена → 401 Unauthorized")
    void getTasks_withoutToken_returns401() {
        webTestClient.get()
                .uri("/ege/tasks/{type}/{count}/{subject}?source={source}",
                        "8", 1, SUBJECT, SOURCE)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    @DisplayName("Неизвестный grade (не ege и не oge) → 404 Not Found")
    void getTasks_invalidGrade_returns404() {
        webTestClient.get()
                .uri("/unknown/tasks/{type}/{count}/{subject}?source={source}",
                        "8", 1, SUBJECT, SOURCE)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    @DisplayName("Запрос без source → все источники")
    void getTasks_withoutSource() {
        webTestClient.get()
                .uri("/ege/tasks/{type}/{count}/{subject}", "8", 1, SUBJECT)
                .header("Authorization", "Bearer " + token)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(TaskDto.class)
                .value(list -> {
                    assertThat(list).hasSize(1);
                    assertThat(list.get(0).getType()).isEqualTo("8");
                });
    }

    private void seed() {
        userRepository.save(UserEntity.builder()
                .externalId(USER_ID)
                .username("testuser")
                .authProvider(AuthProvider.LOCAL)
                .enabled(true)
                .roles(List.of("ROLE_USER"))
                .build());

        List<Long> taskIds = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            TaskEntity task = taskRepository.save(
                    TaskEntity.builder()
                            .grade(GRADE)
                            .subject(SUBJECT)
                            .externalId("ext-" + i)
                            .formulation("Задание " + i)
                            .taskText("Текст")
                            .answer("42")
                            .taskType("8")
                            .source("TEST")
                            .build()
            );
            taskIds.add(task.getId());
        }

        for (Long taskId : taskIds) {
            solvedTaskRepository.save(
                    SolvedTaskEntity.builder()
                            .userId(USER_ID)
                            .taskId(taskId)
                            .externalId("ext-" + taskId)
                            .myself(false)
                            .correct(null)
                            .answeredAt(LocalDateTime.now())
                            .build()
            );
        }
    }
}