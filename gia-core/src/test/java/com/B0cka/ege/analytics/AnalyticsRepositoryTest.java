package com.B0cka.ege.analytics;

import com.B0cka.ege.entity.*;
import com.B0cka.ege.repository.*;
import db.PostgresContainerHolder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;


@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportTestcontainers(PostgresContainerHolder.class)
public class AnalyticsRepositoryTest {

    @Autowired
    private AnalyticsRepository analyticsRepository;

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

    @Autowired
    private TestEntityManager entityManager;

    SeedData data;

    private static final String USER_ID = "test-user";
    private static final String OTHER_USER_ID = "other-user";

    private static final Long GRADE = 11L;
    private static final String SUBJECT = "rus";

    @BeforeEach
    void setUp() {
        data = seed();
        entityManager.flush();
        entityManager.clear();
    }

    private SeedData seed() {
        LocalDateTime now = LocalDateTime.now();

        // 1. Слабое задание: 5 попыток, 1 правильная
        // successRate = 20%
        TaskEntity weakTask = saveTask("8", "Синтаксические нормы", GRADE, SUBJECT);
        saveSolvedAttempts(weakTask, USER_ID, 5, 1, now.minusDays(10));

        // 2. Сильное задание: 5 попыток, 4 правильные
        // successRate = 80%
        TaskEntity strongTask = saveTask("9", "Правописание корней", GRADE, SUBJECT);
        saveSolvedAttempts(strongTask, USER_ID, 5, 4, now.minusDays(5));

        // 3. Мало попыток: 3 попытки
        // В weakness/forgetting не должен попасть из-за HAVING COUNT(*) >= 5
        TaskEntity fewAttemptsTask = saveTask("10", "Правописание приставок", GRADE, SUBJECT);
        saveSolvedAttempts(fewAttemptsTask, USER_ID, 3, 3, now.minusDays(2));

        // 4. Задание, решённое только через варианты
        // 5 попыток, 3 правильные
        // successRate = 60%
        TaskEntity variantOnlyTask = saveTask("11", "Правописание суффиксов", GRADE, SUBJECT);
        saveVariantAttempts(variantOnlyTask, USER_ID, 5, 3, now.minusDays(7));

        // 5. Освоенное задание: 5 попыток, 5 правильных
        // accuracy = 100%
        // должно попасть в mastering
        TaskEntity masteredTask = saveTask("12", "Правописание окончаний", GRADE, SUBJECT);
        saveSolvedAttempts(masteredTask, USER_ID, 5, 5, now.minusDays(3));

        // 6. Давно не практиковался: 5 попыток, 2 правильные
        // последняя практика 40 дней назад
        // successRate = 40%
        // в solvedLastNDays не должен попасть, если N = 30
        TaskEntity oldPracticeTask = saveTask("13", "Правописание НЕ и НИ", GRADE, SUBJECT);
        saveSolvedAttempts(oldPracticeTask, USER_ID, 5, 2, now.minusDays(40));

        // 7. Задания для currentStreak
        // сегодня, вчера, позавчера
        // 3 попытки, но в weakness не попадёт, потому что попыток < 5
        TaskEntity streakTask = saveTask("14", "Слитное и раздельное написание", GRADE, SUBJECT);
        saveSolved(streakTask, USER_ID, true, now);
        saveSolved(streakTask, USER_ID, true, now.minusDays(1));
        saveSolved(streakTask, USER_ID, true, now.minusDays(2));

        // 8. Другой grade
        // Не должен попасть в аналитику для grade = 11
        TaskEntity wrongGradeTask = saveTask("8", "Задание для девятого класса", 9L, SUBJECT);
        saveSolvedAttempts(wrongGradeTask, USER_ID, 5, 5, now.minusDays(1));

        // 9. Другой пользователь
        // Не должен попасть в аналитику текущего USER_ID
        TaskEntity otherUserTask = saveTask("9", "Задание другого пользователя", GRADE, SUBJECT);
        saveSolvedAttempts(otherUserTask, OTHER_USER_ID, 5, 5, now.minusDays(1));

        // 10. Выданное задание, но не самостоятельное решение
        // myself = false
        // Аналитика должна это игнорировать
        saveSolved(weakTask, USER_ID, false, now.minusDays(1), false);

        return new SeedData(
                now,
                weakTask,
                strongTask,
                fewAttemptsTask,
                variantOnlyTask,
                masteredTask,
                oldPracticeTask,
                streakTask,
                wrongGradeTask,
                otherUserTask
        );
    }

    private TaskEntity saveTask(String taskType, String formulation, Long grade, String subject) {
        return taskRepository.save(
                TaskEntity.builder()
                        .grade(grade)
                        .subject(subject)
                        .externalId(UUID.randomUUID().toString())
                        .questionHtml("")
                        .formulation(formulation)
                        .taskText("Тестовый текст задания")
                        .questions("Тестовые вопросы")
                        .answer("1")
                        .taskType(taskType)
                        .solutionHtml("Тестовое решение")
                        .source("TEST")
                        .build()
        );
    }

    private void saveSolvedAttempts(
            TaskEntity task,
            String userId,
            int totalAttempts,
            int correctAttempts,
            LocalDateTime baseDate
    ) {
        for (int i = 0; i < totalAttempts; i++) {
            boolean correct = i < correctAttempts;

            saveSolved(
                    task,
                    userId,
                    correct,
                    baseDate.minusMinutes(i),
                    true
            );
        }
    }

    private void saveSolved(
            TaskEntity task,
            String userId,
            boolean correct,
            LocalDateTime answeredAt
    ) {
        saveSolved(task, userId, correct, answeredAt, true);
    }

    private void saveSolved(
            TaskEntity task,
            String userId,
            boolean correct,
            LocalDateTime answeredAt,
            boolean myself
    ) {
        solvedTaskRepository.save(
                SolvedTaskEntity.builder()
                        .userId(userId)
                        .taskId(task.getId())
                        .externalId(task.getExternalId())
                        .userAnswer("1")
                        .myself(myself)
                        .correct(correct)
                        .answeredAt(answeredAt)
                        .build()
        );
    }

    private void saveVariantAttempts(
            TaskEntity task,
            String userId,
            int totalAttempts,
            int correctAttempts,
            LocalDateTime baseDate
    ) {
        VariantEntity variant = variantRepository.save(
                VariantEntity.builder()
                        .grade(task.getGrade())
                        .subject(task.getSubject())
                        .build()
        );

        for (int i = 0; i < totalAttempts; i++) {
            VariantSubmissionEntity submission = variantSubmissionRepository.save(
                    VariantSubmissionEntity.builder()
                            .variantId(variant.getId())
                            .userId(userId)
                            .submittedAt(baseDate.minusMinutes(i))
                            .build()
            );

            boolean correct = i < correctAttempts;

            variantAnswerRepository.save(
                    VariantAnswerEntity.builder()
                            .taskId(task.getId())
                            .submissionId(submission.getId())
                            .externalId(task.getExternalId())
                            .correct(correct)
                            .userAnswer("1")
                            .build()
            );
        }
    }

    record SeedData(
            LocalDateTime now,
            TaskEntity weakTask,
            TaskEntity strongTask,
            TaskEntity fewAttemptsTask,
            TaskEntity variantOnlyTask,
            TaskEntity masteredTask,
            TaskEntity oldPracticeTask,
            TaskEntity streakTask,
            TaskEntity wrongGradeTask,
            TaskEntity otherUserTask
    ) {
    }


    @Test
    @DisplayName("Проверка метода findWeaknessStats на получение данных")
    public void find_weakness_stats_test(){

        List<WeaknessStatsProjection> stats = analyticsRepository.findWeaknessStats(USER_ID, GRADE, SUBJECT);

        assertThat(stats)
                .extracting(WeaknessStatsProjection::getTaskType)
                .containsExactly("8", "13", "11", "9", "12");

        assertThat(stats)
                .extracting(WeaknessStatsProjection::getTaskType)
                .doesNotContain("10", "14");



    }

    @Test
    @DisplayName("Проверка метода findForgettingStats на получение данных")
    public void find_forgetting_stats_test(){

        var stats = analyticsRepository.findForgettingStats(USER_ID, GRADE, SUBJECT);

        assertThat(stats)
                .extracting(ForgettingStatsProjection::getTaskType)
                .contains("13");

        var oldStat = stats.stream()
                .filter(s -> s.getTaskType().equals("13"))
                .findFirst()
                .orElseThrow();

        assertThat(oldStat.getTotalAttempts()).isEqualTo(5);
        assertThat(oldStat.getCorrectCount()).isEqualTo(2);


    }


    @Test
    @DisplayName("Проверка метода allSolvedTasks на получение данных")
    public void find_all_solved_stats_test(){

        Long total = analyticsRepository.allSolvedTasks(USER_ID, GRADE, SUBJECT);

        assertThat(total).isEqualTo(31);

    }

    @Test
    @DisplayName("Проверка метода allSolvedTasksByTime на получение данных")
    public void find_all_solved_stats_by_time_test(){

        Long total = analyticsRepository.allSolvedTasksByTime(USER_ID, GRADE, SUBJECT, 30L);

        assertThat(total).isEqualTo(26);

    }

    @Test
    @DisplayName("Проверка метода activityUser на получение данных")
    public void find_activity_user_test() {

        List<ActivityAnalProjection> activity =
                analyticsRepository.activityUser(USER_ID, GRADE, SUBJECT, 30L);

        assertThat(activity).hasSize(7);

        long totalAttempts = activity.stream()
                .mapToLong(ActivityAnalProjection::getTotalAttempts)
                .sum();
        assertThat(totalAttempts).isEqualTo(26);

        LocalDate today = data.now().toLocalDate();
        assertThat(activity)
                .filteredOn(a -> a.getSolvedTime().equals(today))
                .singleElement()
                .satisfies(a -> assertThat(a.getTotalAttempts()).isEqualTo(1));

        LocalDate dayBeforeYesterday = today.minusDays(2);
        assertThat(activity)
                .filteredOn(a -> a.getSolvedTime().equals(dayBeforeYesterday))
                .singleElement()
                .satisfies(a -> assertThat(a.getTotalAttempts()).isEqualTo(4));

        LocalDate weakDay = today.minusDays(10);
        assertThat(activity)
                .filteredOn(a -> a.getSolvedTime().equals(weakDay))
                .singleElement()
                .satisfies(a -> assertThat(a.getTotalAttempts()).isEqualTo(5));

        LocalDate oldDay = today.minusDays(40);
        assertThat(activity)
                .extracting(ActivityAnalProjection::getSolvedTime)
                .doesNotContain(oldDay);

        List<LocalDate> dates = activity.stream()
                .map(ActivityAnalProjection::getSolvedTime)
                .toList();

        assertThat(dates).isSorted();
    }


}

