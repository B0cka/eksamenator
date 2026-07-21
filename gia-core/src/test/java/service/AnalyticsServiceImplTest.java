package service;

import com.B0cka.ege.component.TaskTypeRegistry;
import com.B0cka.ege.dto.response.analytics.ForgettingDto;
import com.B0cka.ege.dto.response.analytics.TaskDtoForAnal;
import com.B0cka.ege.repository.AnalyticsRepository;
import com.B0cka.ege.repository.ForgettingStatsProjection;
import com.B0cka.ege.repository.WeaknessStatsProjection;
import com.B0cka.ege.service.impl.AnalyticsServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.offset;
import static org.assertj.core.api.AssertionsForClassTypes.within;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("AnalyticsServiceImpl тесты")
class AnalyticsServiceImplTest {
// Act
    @Mock
    private AnalyticsRepository analyticsRepository;
    @Mock
    private TaskTypeRegistry taskTypeRegistry;

    @InjectMocks
    private AnalyticsServiceImpl analyticsService;

    private static final String USER_ID = "user-external-id-123";
    private static final Long GRADE = 11L;
    private static final String SUBJECT = "rus";

    @BeforeEach
    void setUp() {
        SecurityContext securityContext = mock(SecurityContext.class);
        Authentication authentication = mock(Authentication.class);

        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(USER_ID);

        SecurityContextHolder.setContext(securityContext);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ============= Happy Path =============

    @Test
    @DisplayName("Happy path: несколько проекций корректно маппятся в TaskDtoForStats")
    void getStatsOfWeakness_happyPath() {
        // Arrange
        WeaknessStatsProjection proj1 = createProjection("8", GRADE, SUBJECT, "Задание 8", 10L, 3L);
        WeaknessStatsProjection proj2 = createProjection("12", GRADE, SUBJECT, "Задание 12", 20L, 15L);

        when(analyticsRepository.findWeaknessStats(USER_ID, GRADE, SUBJECT))
                .thenReturn(List.of(proj1, proj2));
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "8")).thenReturn("Орфоэпия");
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "12")).thenReturn("Пунктуация");

        // Act
        List<TaskDtoForAnal> result = analyticsService.getStatsOfWeakness(GRADE, SUBJECT);

        // Assert
        assertThat(result).hasSize(2);

        // Первая проекция: 3/10 = 30%
        TaskDtoForAnal first = result.get(0);
        assertThat(first.getType()).isEqualTo("8");
        assertThat(first.getGrade()).isEqualTo(GRADE);
        assertThat(first.getSubjectTag()).isEqualTo(SUBJECT);
        assertThat(first.getWording()).isEqualTo("Орфоэпия");
        assertThat(first.getTotalAttempts()).isEqualTo(10L);
        assertThat(first.getCorrectCount()).isEqualTo(3L);
        assertThat(first.getSuccessRate()).isEqualTo(30.0f);

        // Вторая проекция: 15/20 = 75%
        TaskDtoForAnal second = result.get(1);
        assertThat(second.getType()).isEqualTo("12");
        assertThat(second.getWording()).isEqualTo("Пунктуация");
        assertThat(second.getSuccessRate()).isEqualTo(75.0f);

        // Проверяем что registry вызывался
        verify(taskTypeRegistry).getDescription(GRADE, SUBJECT, "8");
        verify(taskTypeRegistry).getDescription(GRADE, SUBJECT, "12");
        verify(analyticsRepository).findWeaknessStats(USER_ID, GRADE, SUBJECT);
    }

    // ============= Empty Result =============

    @Test
    @DisplayName("Пустой результат из репозитория → пустой список")
    void getStatsOfWeakness_emptyResult() {
        when(analyticsRepository.findWeaknessStats(USER_ID, GRADE, SUBJECT))
                .thenReturn(Collections.emptyList());

        List<TaskDtoForAnal> result = analyticsService.getStatsOfWeakness(GRADE, SUBJECT);

        assertThat(result).isEmpty();
        verify(taskTypeRegistry, never()).getDescription(anyLong(), anyString(), anyString());
    }

    // ============= calculateSuccessRate через публичный метод =============

    @Test
    @DisplayName("totalAttempts = 0 → successRate = 0")
    void getStatsOfWeakness_zeroTotalAttempts() {
        WeaknessStatsProjection proj = createProjection("8", GRADE, SUBJECT, "Задание", 0L, 0L);
        when(analyticsRepository.findWeaknessStats(USER_ID, GRADE, SUBJECT))
                .thenReturn(List.of(proj));
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "8")).thenReturn("Тип 8");

        List<TaskDtoForAnal> result = analyticsService.getStatsOfWeakness(GRADE, SUBJECT);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getSuccessRate()).isEqualTo(0f);
    }

    @Test
    @DisplayName("totalAttempts = null → successRate = 0")
    void getStatsOfWeakness_nullTotalAttempts() {
        WeaknessStatsProjection proj = createProjection("8", GRADE, SUBJECT, "Задание", null, 5L);
        when(analyticsRepository.findWeaknessStats(USER_ID, GRADE, SUBJECT))
                .thenReturn(List.of(proj));
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "8")).thenReturn("Тип 8");

        List<TaskDtoForAnal> result = analyticsService.getStatsOfWeakness(GRADE, SUBJECT);

        assertThat(result.get(0).getSuccessRate()).isEqualTo(0f);
    }

    @Test
    @DisplayName("correctCount = null → successRate = 0")
    void getStatsOfWeakness_nullCorrectCount() {
        WeaknessStatsProjection proj = createProjection("8", GRADE, SUBJECT, "Задание", 10L, null);
        when(analyticsRepository.findWeaknessStats(USER_ID, GRADE, SUBJECT))
                .thenReturn(List.of(proj));
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "8")).thenReturn("Тип 8");

        List<TaskDtoForAnal> result = analyticsService.getStatsOfWeakness(GRADE, SUBJECT);

        assertThat(result.get(0).getSuccessRate()).isEqualTo(0f);
    }

    @Test
    @DisplayName("Оба null → successRate = 0")
    void getStatsOfWeakness_bothNull() {
        WeaknessStatsProjection proj = createProjection("8", GRADE, SUBJECT, "Задание", null, null);
        when(analyticsRepository.findWeaknessStats(USER_ID, GRADE, SUBJECT))
                .thenReturn(List.of(proj));
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "8")).thenReturn("Тип 8");

        List<TaskDtoForAnal> result = analyticsService.getStatsOfWeakness(GRADE, SUBJECT);

        assertThat(result.get(0).getSuccessRate()).isEqualTo(0f);
    }

    @Test
    @DisplayName("100% correct (5 из 5) → successRate = 100")
    void getStatsOfWeakness_perfectScore() {
        WeaknessStatsProjection proj = createProjection("8", GRADE, SUBJECT, "Задание", 5L, 5L);
        when(analyticsRepository.findWeaknessStats(USER_ID, GRADE, SUBJECT))
                .thenReturn(List.of(proj));
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "8")).thenReturn("Тип 8");

        List<TaskDtoForAnal> result = analyticsService.getStatsOfWeakness(GRADE, SUBJECT);

        assertThat(result.get(0).getSuccessRate()).isEqualTo(100f);
    }

    @Test
    @DisplayName("0% correct (0 из 10) → successRate = 0")
    void getStatsOfWeakness_zeroCorrect() {
        WeaknessStatsProjection proj = createProjection("8", GRADE, SUBJECT, "Задание", 10L, 0L);
        when(analyticsRepository.findWeaknessStats(USER_ID, GRADE, SUBJECT))
                .thenReturn(List.of(proj));
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "8")).thenReturn("Тип 8");

        List<TaskDtoForAnal> result = analyticsService.getStatsOfWeakness(GRADE, SUBJECT);

        assertThat(result.get(0).getSuccessRate()).isEqualTo(0f);
    }

    @Test
    @DisplayName("Дробный процент: 1 из 3 → ~33.33")
    void getStatsOfWeakness_fractionalPercentage() {
        WeaknessStatsProjection proj = createProjection("8", GRADE, SUBJECT, "Задание", 3L, 1L);
        when(analyticsRepository.findWeaknessStats(USER_ID, GRADE, SUBJECT))
                .thenReturn(List.of(proj));
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "8")).thenReturn("Тип 8");

        List<TaskDtoForAnal> result = analyticsService.getStatsOfWeakness(GRADE, SUBJECT);

        assertThat(result.get(0).getSuccessRate()).isCloseTo(33.33f, within(0.01f));
    }

    @Test
    @DisplayName("Положительный тест для getForgettingTopics()")
    void getForgettingTopics_happy_path_test(){

        LocalDateTime lastSolved = LocalDateTime.now().minusDays(14);
        int expectedDaysSince = 14;
        float expectedBaseAcc = 0.8f;
        double expectedDecay = Math.pow(0.95, expectedDaysSince / 7.0);
        float expectedAcc = (float) (expectedBaseAcc * expectedDecay);

        ForgettingStatsProjection proj = createProjection(
                "8", GRADE, SUBJECT, 10L, 8L, lastSolved
        );

        when(analyticsRepository.findForgettingStats(USER_ID, GRADE, SUBJECT)).thenReturn(List.of(proj));
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "8")).thenReturn("Орфоэпия");

        List<ForgettingDto> result = analyticsService.getForgettingTopics(GRADE, SUBJECT);

        assertThat(result).hasSize(1);
        ForgettingDto dto = result.get(0);

        assertThat(dto.getGrade()).isEqualTo(GRADE);
        assertThat(dto.getSubjectTag()).isEqualTo(SUBJECT);
        assertThat(dto.getType()).isEqualTo("8");
        assertThat(dto.getWording()).isEqualTo("Орфоэпия");
        assertThat(dto.getDaysSinceLastPractice()).isEqualTo(expectedDaysSince);
        assertThat(dto.getBaseAccuracy()).isCloseTo(expectedBaseAcc, offset(0.01f));
        assertThat(dto.getExpectedAccuracy()).isCloseTo(expectedAcc, offset(0.01f));

        verify(analyticsRepository).findForgettingStats(USER_ID, GRADE, SUBJECT);
        verify(taskTypeRegistry).getDescription(GRADE, SUBJECT, "8");


    }


    @Test
    @DisplayName("Положительный тест для getForgettingTopics() c несколькими")
    void getForgettingTopics_happy_path_1_more_test(){

        LocalDateTime recent = LocalDateTime.now().minusDays(2);
        LocalDateTime old = LocalDateTime.now().minusDays(30);

        ForgettingStatsProjection proj1 = createProjection("8", GRADE, SUBJECT, 10L, 9L, recent);
        ForgettingStatsProjection proj2 = createProjection("12", GRADE, SUBJECT, 20L, 5L, old);

        when(analyticsRepository.findForgettingStats(USER_ID, GRADE, SUBJECT))
                .thenReturn(List.of(proj1, proj2));
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "8")).thenReturn("Тип 8");
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "12")).thenReturn("Тип 12");

        List<ForgettingDto> result = analyticsService.getForgettingTopics(GRADE, SUBJECT);

        assertThat(result).hasSize(2);
        ForgettingDto recentDto = result.get(0);
        ForgettingDto oldDto = result.get(1);

        assertThat(recentDto.getGrade()).isEqualTo(GRADE);
        assertThat(recentDto.getSubjectTag()).isEqualTo(SUBJECT);
        assertThat(recentDto.getType()).isEqualTo("8");
        assertThat(recentDto.getWording()).isEqualTo("Тип 8");
        assertThat(recentDto.getDaysSinceLastPractice()).isEqualTo(2);
        assertThat(recentDto.getBaseAccuracy()).isCloseTo(0.9f, offset(0.01f));
        float decay1 = (float) Math.pow(0.95, 2.0 / 7.0);
        assertThat(recentDto.getExpectedAccuracy()).isCloseTo(0.9f * decay1, offset(0.01f));


        assertThat(oldDto.getGrade()).isEqualTo(GRADE);
        assertThat(oldDto.getSubjectTag()).isEqualTo(SUBJECT);
        assertThat(oldDto.getType()).isEqualTo("12");
        assertThat(oldDto.getWording()).isEqualTo("Тип 12");
        assertThat(oldDto.getDaysSinceLastPractice()).isEqualTo(30);
        assertThat(oldDto.getBaseAccuracy()).isCloseTo(0.25f, offset(0.01f));
        float decay2 = (float) Math.pow(0.95, 30.0 / 7.0); // ~0.233
        assertThat(oldDto.getExpectedAccuracy()).isCloseTo(0.25f * decay2, offset(0.01f));


        verify(analyticsRepository).findForgettingStats(USER_ID, GRADE, SUBJECT);
        verify(taskTypeRegistry).getDescription(GRADE, SUBJECT, "8");


    }

    @Test
    @DisplayName("Пустой результат из репозитория → пустой список")
    void getForgettingTopics_emptyResult() {
        when(analyticsRepository.findForgettingStats(USER_ID, GRADE, SUBJECT))
                .thenReturn(Collections.emptyList());

        List<ForgettingDto> result = analyticsService.getForgettingTopics(GRADE, SUBJECT);

        assertThat(result).isEmpty();
        verify(taskTypeRegistry, never()).getDescription(anyLong(), anyString(), anyString());
    }


    @Test
    @DisplayName("0 дней прошло → decay = 1.0, expectedAcc = baseAcc")
    void getForgettingTopics_zeroDaysSince() {
        // lastSolvedAt = прямо сейчас
        LocalDateTime lastSolved = LocalDateTime.now();
        ForgettingStatsProjection proj = createProjection("8", GRADE, SUBJECT, 10L, 7L, lastSolved);

        when(analyticsRepository.findForgettingStats(USER_ID, GRADE, SUBJECT))
                .thenReturn(List.of(proj));
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "8")).thenReturn("Тип 8");

        List<ForgettingDto> result = analyticsService.getForgettingTopics(GRADE, SUBJECT);

        assertThat(result.get(0).getDaysSinceLastPractice()).isEqualTo(0);
        assertThat(result.get(0).getBaseAccuracy()).isCloseTo(0.7f, offset(0.01f));
        assertThat(result.get(0).getExpectedAccuracy()).isCloseTo(0.7f, offset(0.01f));
    }

    @Test
    @DisplayName("7 дней прошло → decay ≈ 0.95")
    void getForgettingTopics_exactlyOneWeek() {
        LocalDateTime lastSolved = LocalDateTime.now().minusDays(7);
        ForgettingStatsProjection proj = createProjection("8", GRADE, SUBJECT, 10L, 10L, lastSolved);

        when(analyticsRepository.findForgettingStats(USER_ID, GRADE, SUBJECT))
                .thenReturn(List.of(proj));
        when(taskTypeRegistry.getDescription(GRADE, SUBJECT, "8")).thenReturn("Тип 8");

        List<ForgettingDto> result = analyticsService.getForgettingTopics(GRADE, SUBJECT);

        assertThat(result.get(0).getDaysSinceLastPractice()).isEqualTo(7);
        // baseAcc = 1.0, decay = 0.95^1 = 0.95
        assertThat(result.get(0).getBaseAccuracy()).isCloseTo(1.0f, offset(0.01f));
        assertThat(result.get(0).getExpectedAccuracy()).isCloseTo(0.95f, offset(0.01f));
    }


    // ============= Helpers =============

    private ForgettingStatsProjection createProjection(
            String taskType, Long grade, String subject,
            Long totalAttempts, Long correctCount, LocalDateTime lastSolvedAt) {

        ForgettingStatsProjection proj = mock(ForgettingStatsProjection.class);
        when(proj.getTaskType()).thenReturn(taskType);
        when(proj.getGrade()).thenReturn(grade);
        when(proj.getSubject()).thenReturn(subject);
        when(proj.getTotalAttempts()).thenReturn(totalAttempts);
        when(proj.getCorrectCount()).thenReturn(correctCount);
        when(proj.getLastSolvedAt()).thenReturn(lastSolvedAt);
        return proj;
    }

    private WeaknessStatsProjection createProjection(
            String taskType, Long grade, String subject,
            String formulation, Long totalAttempts, Long correctCount) {

        WeaknessStatsProjection proj = mock(WeaknessStatsProjection.class);
        when(proj.getTaskType()).thenReturn(taskType);
        when(proj.getGrade()).thenReturn(grade);
        when(proj.getSubject()).thenReturn(subject);
        when(proj.getFormulation()).thenReturn(formulation);
        when(proj.getTotalAttempts()).thenReturn(totalAttempts);
        when(proj.getCorrectCount()).thenReturn(correctCount);
        return proj;
    }
}