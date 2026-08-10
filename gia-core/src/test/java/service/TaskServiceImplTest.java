package service;

import com.B0cka.ege.component.cache.TaskIdCache;
import com.B0cka.ege.component.cache.UserProgressCache;
import com.B0cka.ege.dto.response.TaskDto;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.ex.NotFoundException;
import com.B0cka.ege.repository.SolvedTaskRepository;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.repository.UserRepository;
import com.B0cka.ege.service.impl.TaskHistoryService;
import com.B0cka.ege.service.impl.TaskServiceImpl;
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

import java.util.*;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("TaskServiceImpl тесты")
@MockitoSettings(strictness = Strictness.LENIENT)
class TaskServiceImplTest {

    @Mock private TaskRepository taskRepository;
    @Mock private SolvedTaskRepository solvedTaskRepository;
    @Mock private UserProgressCache userCache;
    @Mock private UserRepository userRepository;
    @Mock private TaskIdCache taskIdCache;
    @Mock private TaskHistoryService taskHistoryService;

    @InjectMocks
    private TaskServiceImpl taskService;

    private static final String USER_ID = "user-external-id-123";
    private static final Long GRADE = 11L;
    private static final String SUBJECT = "rus";
    private static final String TYPE = "8";
    private static final String SOURCE = "TEST";   // ← добавлено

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

    // ============= generateUniqueVariantByGradeAndTypeAndSubject =============

    @Test
    @DisplayName("Happy path: задачи из кэша, частично решены")
    void generateUniqueVariant_happyPath() {
        UserEntity user = UserEntity.builder().externalId(USER_ID).build();
        when(userRepository.findByExternalId(USER_ID)).thenReturn(Optional.of(user));

        Set<Long> allIds = Set.of(1L, 2L, 3L, 4L, 5L);
        when(taskIdCache.getIdsByTypeAndGradeAndSubject(TYPE, GRADE, SUBJECT)).thenReturn(allIds);

        Set<Long> solvedIds = Set.of(1L, 2L);
        when(userCache.getSolvedIds(USER_ID, GRADE, SUBJECT)).thenReturn(solvedIds);

        TaskEntity task3 = buildTaskEntity(3L, "ext-3");
        TaskEntity task4 = buildTaskEntity(4L, "ext-4");
        TaskEntity task5 = buildTaskEntity(5L, "ext-5");
        when(taskRepository.findAllById(any())).thenReturn(List.of(task3, task4, task5));

        List<TaskDto> result = taskService.generateUniqueVariantByGradeAndTypeAndSubject(
                GRADE, TYPE, 3, SUBJECT, SOURCE);   // ← +SOURCE

        assertThat(result).hasSize(3);
        assertThat(result).extracting(TaskDto::getId)
                .containsExactlyInAnyOrder("ext-3", "ext-4", "ext-5");

        verify(userCache).addSolvedToCache(eq(USER_ID), any(), eq(GRADE), eq(SUBJECT));
        verify(taskRepository, atLeastOnce()).findAllById(any());
    }

    @Test
    @DisplayName("User not found → NotFoundException")
    void generateUniqueVariant_userNotFound() {
        when(userRepository.findByExternalId(USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                taskService.generateUniqueVariantByGradeAndTypeAndSubject(
                        GRADE, TYPE, 5, SUBJECT, SOURCE)   // ← +SOURCE
        ).isInstanceOf(NotFoundException.class)
                .hasMessageContaining(USER_ID);

        verify(taskIdCache, never())
                .getIdsByTypeAndGradeAndSubject(anyString(), anyLong(), anyString());
    }

    @Test
    @DisplayName("Cache miss → fallback to DB")
    void generateUniqueVariant_cacheMiss_fallbackToDb() {
        UserEntity user = UserEntity.builder().externalId(USER_ID).build();
        when(userRepository.findByExternalId(USER_ID)).thenReturn(Optional.of(user));

        when(taskIdCache.getIdsByTypeAndGradeAndSubject(TYPE, GRADE, SUBJECT))
                .thenReturn(Collections.emptySet());

        List<Long> dbIds = List.of(10L, 20L, 30L);
        when(taskRepository.findIdsByGradeAndTaskTypeAndSubject(GRADE, TYPE, SUBJECT))
                .thenReturn(dbIds);

        when(userCache.getSolvedIds(USER_ID, GRADE, SUBJECT)).thenReturn(Collections.emptySet());

        TaskEntity t1 = buildTaskEntity(10L, "ext-10");
        TaskEntity t2 = buildTaskEntity(20L, "ext-20");
        TaskEntity t3 = buildTaskEntity(30L, "ext-30");
        when(taskRepository.findAllById(any())).thenReturn(List.of(t1, t2, t3));

        List<TaskDto> result = taskService.generateUniqueVariantByGradeAndTypeAndSubject(
                GRADE, TYPE, 5, SUBJECT, SOURCE);   // ← +SOURCE

        assertThat(result).hasSize(3);
        verify(taskRepository).findIdsByGradeAndTaskTypeAndSubject(GRADE, TYPE, SUBJECT);
    }

    @Test
    @DisplayName("Cache miss AND DB empty → пустой список")
    void generateUniqueVariant_cacheMiss_dbEmpty() {
        UserEntity user = UserEntity.builder().externalId(USER_ID).build();
        when(userRepository.findByExternalId(USER_ID)).thenReturn(Optional.of(user));

        when(taskIdCache.getIdsByTypeAndGradeAndSubject(TYPE, GRADE, SUBJECT))
                .thenReturn(Collections.emptySet());
        when(taskRepository.findIdsByGradeAndTaskTypeAndSubject(GRADE, TYPE, SUBJECT))
                .thenReturn(Collections.emptyList());

        List<TaskDto> result = taskService.generateUniqueVariantByGradeAndTypeAndSubject(
                GRADE, TYPE, 5, SUBJECT, SOURCE);   // ← +SOURCE

        assertThat(result).isEmpty();
        verify(userCache, never()).getSolvedIds(anyString(), anyLong(), anyString());
    }

    @Test
    @DisplayName("Все задачи решены → clearSolved + выдать заново")
    void generateUniqueVariant_allSolved_resetAndReturn() {
        UserEntity user = UserEntity.builder().externalId(USER_ID).build();
        when(userRepository.findByExternalId(USER_ID)).thenReturn(Optional.of(user));

        Set<Long> allIds = Set.of(1L, 2L);
        when(taskIdCache.getIdsByTypeAndGradeAndSubject(TYPE, GRADE, SUBJECT)).thenReturn(allIds);
        when(userCache.getSolvedIds(USER_ID, GRADE, SUBJECT)).thenReturn(Set.of(1L, 2L));

        TaskEntity t1 = buildTaskEntity(1L, "ext-1");
        TaskEntity t2 = buildTaskEntity(2L, "ext-2");
        when(taskRepository.findAllById(any())).thenReturn(List.of(t1, t2));

        List<TaskDto> result = taskService.generateUniqueVariantByGradeAndTypeAndSubject(
                GRADE, TYPE, 2, SUBJECT, SOURCE);   // ← +SOURCE

        assertThat(result).hasSize(2);
        verify(userCache).clearSolved(USER_ID, GRADE, SUBJECT);
        verify(userCache).addSolvedToCache(eq(USER_ID), anyList(), eq(GRADE), eq(SUBJECT));
    }

    @Test
    @DisplayName("count больше доступных → вернуть столько, сколько есть")
    void generateUniqueVariant_countExceedsAvailable() {
        UserEntity user = UserEntity.builder().externalId(USER_ID).build();
        when(userRepository.findByExternalId(USER_ID)).thenReturn(Optional.of(user));

        Set<Long> allIds = Set.of(1L, 2L);
        when(taskIdCache.getIdsByTypeAndGradeAndSubject(TYPE, GRADE, SUBJECT)).thenReturn(allIds);
        when(userCache.getSolvedIds(USER_ID, GRADE, SUBJECT)).thenReturn(Collections.emptySet());

        TaskEntity t1 = buildTaskEntity(1L, "ext-1");
        TaskEntity t2 = buildTaskEntity(2L, "ext-2");
        when(taskRepository.findAllById(any())).thenReturn(List.of(t1, t2));

        List<TaskDto> result = taskService.generateUniqueVariantByGradeAndTypeAndSubject(
                GRADE, TYPE, 10, SUBJECT, SOURCE);   // ← +SOURCE

        assertThat(result).hasSize(2);
    }

    // ============= pickTasksForVariant =============

    @Test
    @DisplayName("pickTasksForVariant: happy path")
    void pickTasksForVariant_happyPath() {
        UserEntity user = UserEntity.builder().externalId(USER_ID).build();
        when(userRepository.findByExternalId(USER_ID)).thenReturn(Optional.of(user));

        Set<Long> allIds = Set.of(1L, 2L, 3L, 4L, 5L);
        when(taskIdCache.getIdsByTypeAndGradeAndSubject(TYPE, GRADE, SUBJECT)).thenReturn(allIds);

        TaskEntity t1 = buildTaskEntity(1L, "ext-1");
        TaskEntity t2 = buildTaskEntity(2L, "ext-2");
        TaskEntity t3 = buildTaskEntity(3L, "ext-3");
        when(taskRepository.findAllById(any())).thenReturn(List.of(t1, t2, t3));

        List<TaskDto> result = taskService.pickTasksForVariant(
                GRADE, TYPE, 3, SUBJECT, SOURCE);   // ← +SOURCE

        assertThat(result).hasSize(3);
        verify(userCache, never()).getSolvedIds(anyString(), anyLong(), anyString());
        verify(userCache, never()).addSolvedToCache(anyString(), anyList(), anyLong(), anyString());
    }

    @Test
    @DisplayName("pickTasksForVariant: user not found")
    void pickTasksForVariant_userNotFound() {
        when(userRepository.findByExternalId(USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                taskService.pickTasksForVariant(GRADE, TYPE, 5, SUBJECT, SOURCE)   // ← +SOURCE
        ).isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("pickTasksForVariant: cache miss + DB empty")
    void pickTasksForVariant_cacheMiss_dbEmpty() {
        UserEntity user = UserEntity.builder().externalId(USER_ID).build();
        when(userRepository.findByExternalId(USER_ID)).thenReturn(Optional.of(user));

        when(taskIdCache.getIdsByTypeAndGradeAndSubject(TYPE, GRADE, SUBJECT))
                .thenReturn(Collections.emptySet());
        when(taskRepository.findIdsByGradeAndTaskTypeAndSubject(GRADE, TYPE, SUBJECT))
                .thenReturn(Collections.emptyList());

        List<TaskDto> result = taskService.pickTasksForVariant(
                GRADE, TYPE, 5, SUBJECT, SOURCE);   // ← +SOURCE

        assertThat(result).isEmpty();
    }

    // ============= getTaskByExternalIdAndGradeAndSubject =============

    @Test
    @DisplayName("getTask: задача найдена")
    void getTask_found() {
        String externalId = "ext-123";
        TaskEntity task = buildTaskEntity(1L, externalId);
        when(taskRepository.findByExternalIdAndGradeAndSubjectAndSource(
                externalId, GRADE, SUBJECT, SOURCE))   // ← новый метод + SOURCE
                .thenReturn(Optional.of(task));

        TaskDto result = taskService.getTaskByExternalIdAndGradeAndSubject(
                externalId, GRADE, SUBJECT, SOURCE);   // ← +SOURCE

        assertThat(result).isNotNull();
        assertThat(result.getId()).isEqualTo(externalId);
        assertThat(result.getGrade()).isEqualTo(GRADE);
        assertThat(result.getSubjectTag()).isEqualTo(SUBJECT);
    }

    @Test
    @DisplayName("getTask: задача не найдена → NotFoundException")
    void getTask_notFound() {
        String externalId = "nonexistent";
        when(taskRepository.findByExternalIdAndGradeAndSubjectAndSource(
                externalId, GRADE, SUBJECT, SOURCE))   // ← новый метод + SOURCE
                .thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                taskService.getTaskByExternalIdAndGradeAndSubject(
                        externalId, GRADE, SUBJECT, SOURCE)   // ← +SOURCE
        ).isInstanceOf(NotFoundException.class)
                .hasMessageContaining("Такого задания нет");
    }

    // ============= taskHistoryService =============

    @Test
    @DisplayName("BUG FIX: taskHistoryService вызывается через инжектированный бин")
    void generateUniqueVariant_callsTaskHistoryService_NOT_self() {
        UserEntity user = UserEntity.builder().externalId(USER_ID).build();
        when(userRepository.findByExternalId(USER_ID)).thenReturn(Optional.of(user));

        Set<Long> allIds = Set.of(1L, 2L, 3L);
        when(taskIdCache.getIdsByTypeAndGradeAndSubject(TYPE, GRADE, SUBJECT)).thenReturn(allIds);
        when(userCache.getSolvedIds(USER_ID, GRADE, SUBJECT)).thenReturn(Collections.emptySet());

        TaskEntity t1 = buildTaskEntity(1L, "ext-1");
        TaskEntity t2 = buildTaskEntity(2L, "ext-2");
        when(taskRepository.findAllById(anyList())).thenReturn(List.of(t1, t2));

        taskService.generateUniqueVariantByGradeAndTypeAndSubject(
                GRADE, TYPE, 2, SUBJECT, SOURCE);   // ← +SOURCE

        verify(taskHistoryService, times(1))
                .saveIssuedTasksAsync(eq(USER_ID), anyList(), eq(GRADE), eq(SUBJECT));
    }

    @Test
    @DisplayName("Fallback: в source меньше задач, чем запрошено → выдаются задачи из всех sources")
    void generateUniqueVariant_with_mixed_sources() {
        UserEntity user = UserEntity.builder().externalId(USER_ID).build();
        when(userRepository.findByExternalId(USER_ID)).thenReturn(Optional.of(user));

        Set<Long> allIds = Set.of(1L, 2L);
        when(taskIdCache.getIdsByTypeAndGradeAndSubject(TYPE, GRADE, SUBJECT)).thenReturn(allIds);
        when(userCache.getSolvedIds(USER_ID, GRADE, SUBJECT)).thenReturn(Collections.emptySet());



        TaskEntity t1 = TaskEntity.builder()
                .id(1L)
                .externalId("ex-1")
                .grade(GRADE)
                .subject(SUBJECT)
                .taskType(TYPE)
                .formulation("Тестовая формулировка")
                .taskText("Тестовый текст")
                .answer("42")
                .source("TEST-01")
                .build();

        TaskEntity t2 = TaskEntity.builder()
                .id(2L)
                .externalId("ex-2")
                .grade(GRADE)
                .subject(SUBJECT)
                .taskType(TYPE)
                .formulation("Тестовая формулировка")
                .taskText("Тестовый текст")
                .answer("42")
                .source("TEST-02")
                .build();

        when(taskRepository.findAllById(any())).thenReturn(List.of(t1, t2));

        List<TaskDto> res =  taskService.generateUniqueVariantByGradeAndTypeAndSubject(
                GRADE, TYPE, 2, SUBJECT, "TEST-01");

        Set<String> sources = res.stream().map(TaskDto::getSource).collect(Collectors.toSet());

        assertThat(res.size()).isEqualTo(2);
        assertThat(sources.size()).isEqualTo(2);

    }

    // ============= helpers =============

    private TaskEntity buildTaskEntity(Long id, String externalId) {
        return TaskEntity.builder()
                .id(id)
                .externalId(externalId)
                .grade(GRADE)
                .subject(SUBJECT)
                .taskType(TYPE)
                .formulation("Тестовая формулировка")
                .taskText("Тестовый текст")
                .answer("42")
                .source("TEST")
                .build();
    }


}