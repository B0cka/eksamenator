package service;

import com.B0cka.ege.dto.request.variant.*;
import com.B0cka.ege.dto.response.TaskDto;
import com.B0cka.ege.dto.response.VariantHistoryItemDto;
import com.B0cka.ege.dto.response.VariantResponseDto;
import com.B0cka.ege.dto.response.VariantResultDto;
import com.B0cka.ege.entity.*;
import com.B0cka.ege.ex.NotFoundException;
import com.B0cka.ege.repository.*;
import com.B0cka.ege.service.TaskService;
import com.B0cka.ege.service.impl.VariantServiceImpl;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("VariantServiceImpl — юнит-тесты")
class VariantServiceImplTest {

    @Mock private TaskService taskService;
    @Mock private TaskRepository taskRepository;
    @Mock private VariantRepository variantRepository;
    @Mock private VariantSubmissionRepository variantSubmissionRepository;
    @Mock private VariantAnswerRepository variantAnswerRepository;

    @InjectMocks
    private VariantServiceImpl variantService;

    private static final String USER_ID = "user-ext-123";
    private static final Long GRADE = 11L;
    private static final String SUBJECT = "rus";
    private static final String SOURCE = "TEST";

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

    // ==================== createVariant ====================

    @Nested
    @DisplayName("createVariant")
    class CreateVariantTests {

        @Test
        @DisplayName("happy path: несколько типов задач, вариант сохраняется")
        void createVariant_happyPath() {
            VariantGenerateRequestDto request = buildRequest(
                    new TaskReq("8", 2),
                    new TaskReq("12", 1)
            );

            TaskDto dto1 = TaskDto.builder().id("ext-1").type("8").build();
            TaskDto dto2 = TaskDto.builder().id("ext-2").type("8").build();
            TaskDto dto3 = TaskDto.builder().id("ext-3").type("12").build();

            when(taskService.pickTasksForVariant(GRADE, "8", 2, SUBJECT, SOURCE))
                    .thenReturn(List.of(dto1, dto2));
            when(taskService.pickTasksForVariant(GRADE, "12", 1, SUBJECT, SOURCE))
                    .thenReturn(List.of(dto3));

            TaskEntity e1 = taskEntity(1L, "ext-1");
            TaskEntity e2 = taskEntity(2L, "ext-2");
            TaskEntity e3 = taskEntity(3L, "ext-3");
            when(taskRepository.findAllByExternalIdIn(List.of("ext-1", "ext-2", "ext-3")))
                    .thenReturn(List.of(e1, e2, e3));

            when(variantRepository.save(any(VariantEntity.class)))
                    .thenAnswer(inv -> {
                        VariantEntity v = inv.getArgument(0);
                        v.setId(10L);
                        return v;
                    });

            VariantResponseDto result = variantService.createVariant(request);

            assertThat(result.getId()).isEqualTo(10L);
            assertThat(result.getTaskDtos()).hasSize(3);
            assertThat(result.getTaskDtos()).extracting(TaskDto::getId)
                    .containsExactlyInAnyOrder("ext-1", "ext-2", "ext-3");

            verify(taskService).pickTasksForVariant(GRADE, "8", 2, SUBJECT, SOURCE);
            verify(taskService).pickTasksForVariant(GRADE, "12", 1, SUBJECT, SOURCE);

            ArgumentCaptor<VariantEntity> captor = ArgumentCaptor.forClass(VariantEntity.class);
            verify(variantRepository).save(captor.capture());
            assertThat(captor.getValue().getGrade()).isEqualTo(GRADE);
            assertThat(captor.getValue().getSubject()).isEqualTo(SUBJECT);
            assertThat(captor.getValue().getTaskEntities()).hasSize(3);
        }

        @Test
        @DisplayName("дедупликация: одна и та же задача в двух запросах типа")
        void createVariant_deduplication() {
            VariantGenerateRequestDto request = buildRequest(
                    new TaskReq("8", 2),
                    new TaskReq("8", 1)
            );

            TaskDto dto = TaskDto.builder().id("ext-1").type("8").build();
            when(taskService.pickTasksForVariant(GRADE, "8", 2, SUBJECT, SOURCE))
                    .thenReturn(List.of(dto));
            when(taskService.pickTasksForVariant(GRADE, "8", 1, SUBJECT, SOURCE))
                    .thenReturn(List.of(dto));

            TaskEntity e1 = taskEntity(1L, "ext-1");
            when(taskRepository.findAllByExternalIdIn(List.of("ext-1")))
                    .thenReturn(List.of(e1));
            when(variantRepository.save(any(VariantEntity.class)))
                    .thenAnswer(inv -> {
                        VariantEntity v = inv.getArgument(0);
                        v.setId(10L);
                        return v;
                    });

            VariantResponseDto result = variantService.createVariant(request);

            assertThat(result.getTaskDtos()).hasSize(1);
            assertThat(result.getTaskDtos().get(0).getId()).isEqualTo("ext-1");
            verify(taskRepository).findAllByExternalIdIn(List.of("ext-1"));
        }

        @Test
        @DisplayName("пустой список задач -> пустой вариант")
        void createVariant_emptyTasks() {
            VariantGenerateRequestDto request = buildRequest();

            when(taskRepository.findAllByExternalIdIn(List.of()))
                    .thenReturn(List.of());
            when(variantRepository.save(any(VariantEntity.class)))
                    .thenAnswer(inv -> {
                        VariantEntity v = inv.getArgument(0);
                        v.setId(10L);
                        return v;
                    });

            VariantResponseDto result = variantService.createVariant(request);

            assertThat(result.getId()).isEqualTo(10L);
            assertThat(result.getTaskDtos()).isEmpty();
        }

        @Test
        @DisplayName("задачи для варианта сохраняются в связке вариант-задачи")
        void createVariant_entitiesLinkedToVariant() {
            VariantGenerateRequestDto request = buildRequest(new TaskReq("8", 1));
            TaskDto dto = TaskDto.builder().id("ext-1").type("8").build();
            when(taskService.pickTasksForVariant(GRADE, "8", 1, SUBJECT, SOURCE))
                    .thenReturn(List.of(dto));

            TaskEntity e1 = taskEntity(1L, "ext-1");
            when(taskRepository.findAllByExternalIdIn(List.of("ext-1")))
                    .thenReturn(List.of(e1));
            when(variantRepository.save(any(VariantEntity.class)))
                    .thenAnswer(inv -> inv.getArgument(0));

            variantService.createVariant(request);

            ArgumentCaptor<VariantEntity> captor = ArgumentCaptor.forClass(VariantEntity.class);
            verify(variantRepository).save(captor.capture());
            assertThat(captor.getValue().getTaskEntities())
                    .extracting(TaskEntity::getExternalId)
                    .containsExactly("ext-1");
        }
    }

    // ==================== getVariantById ====================

    @Nested
    @DisplayName("getVariantById")
    class GetVariantByIdTests {

        @Test
        @DisplayName("вариант найден -> возвращаются задачи")
        void getVariantById_found() {
            TaskEntity e1 = taskEntity(1L, "ext-1");
            VariantEntity variant = VariantEntity.builder()
                    .id(10L).grade(GRADE).subject(SUBJECT)
                    .taskEntities(new LinkedHashSet<>(List.of(e1)))
                    .build();

            when(variantRepository.findByIdWithTasks(10L)).thenReturn(Optional.of(variant));

            VariantResponseDto result = variantService.getVariantById(10L);

            assertThat(result.getId()).isEqualTo(10L);
            assertThat(result.getTaskDtos()).hasSize(1);
            assertThat(result.getTaskDtos().get(0).getId()).isEqualTo("ext-1");
        }

        @Test
        @DisplayName("вариант не найден -> NotFoundException")
        void getVariantById_notFound() {
            when(variantRepository.findById(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> variantService.getVariantById(999L))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessageContaining("Вариант не найден");
        }
    }

    // ==================== submitVariant ====================

    @Nested
    @DisplayName("submitVariant")
    class SubmitVariantTests {

        @Test
        @DisplayName("happy path: подсчёт правильных и неправильных ответов")
        void submitVariant_happyPath() {
            VariantEntity variant = VariantEntity.builder().id(10L).build();
            when(variantRepository.findById(10L)).thenReturn(Optional.of(variant));
            when(variantSubmissionRepository.save(any(VariantSubmissionEntity.class)))
                    .thenAnswer(inv -> {
                        VariantSubmissionEntity s = inv.getArgument(0);
                        s.setId(100L);
                        return s;
                    });

            TaskEntity task1 = taskEntityWithAnswer(1L, "ext-1", "42");
            TaskEntity task2 = taskEntityWithAnswer(2L, "ext-2", "100");
            when(taskRepository.findAllByExternalIdIn(List.of("ext-1", "ext-2")))
                    .thenReturn(List.of(task1, task2));

            VariantSubmitRequestDto request = submitRequest(10L,
                    new Submit("ext-1", "42"),   // правильно
                    new Submit("ext-2", "99")    // неправильно
            );

            VariantResultDto result = variantService.submitVariant(request);

            assertThat(result.getVariantId()).isEqualTo(10L);
            assertThat(result.getSubmissionId()).isEqualTo(100L);
            assertThat(result.getTotal()).isEqualTo(2);
            assertThat(result.getCorrect()).isEqualTo(1);
            assertThat(result.getWrong()).isEqualTo(1);
            assertThat(result.getTasks()).hasSize(2);

            ArgumentCaptor<VariantSubmissionEntity> subCaptor =
                    ArgumentCaptor.forClass(VariantSubmissionEntity.class);
            verify(variantSubmissionRepository).save(subCaptor.capture());
            assertThat(subCaptor.getValue().getUserId()).isEqualTo(USER_ID);
            assertThat(subCaptor.getValue().getVariantId()).isEqualTo(10L);

            ArgumentCaptor<List<VariantAnswerEntity>> ansCaptor =
                    ArgumentCaptor.forClass(List.class);
            verify(variantAnswerRepository).saveAll(ansCaptor.capture());
            assertThat(ansCaptor.getValue()).hasSize(2);
            assertThat(ansCaptor.getValue())
                    .extracting(VariantAnswerEntity::getCorrect)
                    .containsExactlyInAnyOrder(true, false);
        }

        @Test
        @DisplayName("нормализация: пробелы и регистр игнорируются")
        void submitVariant_normalization() {
            VariantEntity variant = VariantEntity.builder().id(10L).build();
            when(variantRepository.findById(10L)).thenReturn(Optional.of(variant));
            when(variantSubmissionRepository.save(any(VariantSubmissionEntity.class)))
                    .thenAnswer(inv -> {
                        VariantSubmissionEntity s = inv.getArgument(0);
                        s.setId(100L);
                        return s;
                    });

            TaskEntity task1 = taskEntityWithAnswer(1L, "ext-1", "42");
            TaskEntity task2 = taskEntityWithAnswer(2L, "ext-2", "ABC");
            when(taskRepository.findAllByExternalIdIn(List.of("ext-1", "ext-2")))
                    .thenReturn(List.of(task1, task2));

            VariantSubmitRequestDto request = submitRequest(10L,
                    new Submit("ext-1", " 4 2 "),   // пробелы внутри и снаружи
                    new Submit("ext-2", "abc")      // нижний регистр
            );

            VariantResultDto result = variantService.submitVariant(request);

            assertThat(result.getCorrect()).isEqualTo(2);
            assertThat(result.getWrong()).isZero();
        }

        @Test
        @DisplayName("вариант не найден -> NotFoundException")
        void submitVariant_variantNotFound() {
            when(variantRepository.findById(999L)).thenReturn(Optional.empty());

            VariantSubmitRequestDto request = submitRequest(999L,
                    new Submit("ext-1", "42"));

            assertThatThrownBy(() -> variantService.submitVariant(request))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessageContaining("Вариант не найден");

            verify(variantSubmissionRepository, never()).save(any());
        }

        @Test
        @DisplayName("задача не найдена -> NotFoundException с указанием externalId")
        void submitVariant_taskNotFound() {
            VariantEntity variant = VariantEntity.builder().id(10L).build();
            when(variantRepository.findById(10L)).thenReturn(Optional.of(variant));
            when(variantSubmissionRepository.save(any(VariantSubmissionEntity.class)))
                    .thenAnswer(inv -> {
                        VariantSubmissionEntity s = inv.getArgument(0);
                        s.setId(100L);
                        return s;
                    });
            when(taskRepository.findAllByExternalIdIn(anyList()))
                    .thenReturn(Collections.emptyList());

            VariantSubmitRequestDto request = submitRequest(10L,
                    new Submit("nonexistent", "42"));

            assertThatThrownBy(() -> variantService.submitVariant(request))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessageContaining("nonexistent");

            verify(variantAnswerRepository, never()).saveAll(anyList());
        }
    }

    // ==================== getVariantResult ====================

    @Nested
    @DisplayName("getVariantResult")
    class GetVariantResultTests {

        @Test
        @DisplayName("результат найден -> корректные итоги")
        void getVariantResult_found() {
            VariantSubmissionEntity submission = VariantSubmissionEntity.builder()
                    .id(100L).variantId(10L).userId(USER_ID).build();
            when(variantSubmissionRepository.findById(100L))
                    .thenReturn(Optional.of(submission));

            VariantAnswerEntity a1 = VariantAnswerEntity.builder()
                    .submissionId(100L).externalId("ext-1").correct(true).build();
            VariantAnswerEntity a2 = VariantAnswerEntity.builder()
                    .submissionId(100L).externalId("ext-2").correct(false).build();
            VariantAnswerEntity a3 = VariantAnswerEntity.builder()
                    .submissionId(100L).externalId("ext-3").correct(true).build();
            when(variantAnswerRepository.findAllBySubmissionId(100L))
                    .thenReturn(List.of(a1, a2, a3));

            VariantResultDto result = variantService.getVariantResult(100L);

            assertThat(result.getVariantId()).isEqualTo(10L);
            assertThat(result.getSubmissionId()).isEqualTo(100L);
            assertThat(result.getTotal()).isEqualTo(3);
            assertThat(result.getCorrect()).isEqualTo(2);
            assertThat(result.getWrong()).isEqualTo(1);
            assertThat(result.getTasks()).hasSize(3);
        }

        @Test
        @DisplayName("не найден -> NotFoundException")
        void getVariantResult_notFound() {
            when(variantSubmissionRepository.findById(999L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> variantService.getVariantResult(999L))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessageContaining("Результат варианта не найден");
        }
    }

    // ==================== getVariantHistory ====================

    @Nested
    @DisplayName("getVariantHistory")
    class GetVariantHistoryTests {

        @Test
        @DisplayName("фильтрация по времени: старые отправки отбрасываются")
        void getVariantHistory_timeFilter() {
            LocalDateTime now = LocalDateTime.now();

            VariantSubmissionEntity fresh = VariantSubmissionEntity.builder()
                    .id(1L).variantId(10L).userId(USER_ID)
                    .submittedAt(now.minusHours(1)).build();
            VariantSubmissionEntity stale = VariantSubmissionEntity.builder()
                    .id(2L).variantId(10L).userId(USER_ID)
                    .submittedAt(now.minusHours(50)).build();

            when(variantSubmissionRepository.findAllByUserId(USER_ID))
                    .thenReturn(List.of(fresh, stale));

            VariantEntity variant = VariantEntity.builder()
                    .id(10L).grade(GRADE).subject(SUBJECT).build();
            when(variantRepository.findById(10L)).thenReturn(Optional.of(variant));

            VariantAnswerEntity a1 = VariantAnswerEntity.builder()
                    .submissionId(1L).correct(true).build();
            when(variantAnswerRepository.findAllBySubmissionId(1L))
                    .thenReturn(List.of(a1));

            List<VariantHistoryItemDto> result =
                    variantService.getVariantHistory(GRADE, SUBJECT, 24);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getVariantId()).isEqualTo(10L);
            assertThat(result.get(0).getSubmissionId()).isEqualTo(1L);
            assertThat(result.get(0).getTotal()).isEqualTo(1);
            assertThat(result.get(0).getCorrect()).isEqualTo(1);
            assertThat(result.get(0).getWrong()).isZero();
        }

        @Test
        @DisplayName("фильтрация по grade/subject: чужие варианты отбрасываются")
        void getVariantHistory_subjectFilter() {
            LocalDateTime now = LocalDateTime.now();

            VariantSubmissionEntity subRus = VariantSubmissionEntity.builder()
                    .id(1L).variantId(10L).userId(USER_ID)
                    .submittedAt(now.minusHours(1)).build();
            VariantSubmissionEntity subMath = VariantSubmissionEntity.builder()
                    .id(2L).variantId(20L).userId(USER_ID)
                    .submittedAt(now.minusHours(1)).build();

            when(variantSubmissionRepository.findAllByUserId(USER_ID))
                    .thenReturn(List.of(subRus, subMath));

            VariantEntity variantRus = VariantEntity.builder()
                    .id(10L).grade(GRADE).subject("rus").build();
            VariantEntity variantMath = VariantEntity.builder()
                    .id(20L).grade(GRADE).subject("math").build();
            when(variantRepository.findById(10L)).thenReturn(Optional.of(variantRus));
            when(variantRepository.findById(20L)).thenReturn(Optional.of(variantMath));

            VariantAnswerEntity a1 = VariantAnswerEntity.builder()
                    .submissionId(1L).correct(true).build();
            when(variantAnswerRepository.findAllBySubmissionId(1L))
                    .thenReturn(List.of(a1));

            List<VariantHistoryItemDto> result =
                    variantService.getVariantHistory(GRADE, "rus", 24);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getSubject()).isEqualTo("rus");
            assertThat(result.get(0).getVariantId()).isEqualTo(10L);
        }

        @Test
        @DisplayName("небезопасные hours (null/0/отрицательные) -> fallback 24")
        void getVariantHistory_unsafeHoursFallback() {
            LocalDateTime now = LocalDateTime.now();

            VariantSubmissionEntity sub = VariantSubmissionEntity.builder()
                    .id(1L).variantId(10L).userId(USER_ID)
                    .submittedAt(now.minusHours(30)).build();
            when(variantSubmissionRepository.findAllByUserId(USER_ID))
                    .thenReturn(List.of(sub));

            VariantEntity variant = VariantEntity.builder()
                    .id(10L).grade(GRADE).subject(SUBJECT).build();
            when(variantRepository.findById(10L)).thenReturn(Optional.of(variant));

            // hours = null -> fallback 24, отправка 30 часов назад отбрасывается
            List<VariantHistoryItemDto> result =
                    variantService.getVariantHistory(GRADE, SUBJECT, null);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("пустая история -> пустой список")
        void getVariantHistory_empty() {
            when(variantSubmissionRepository.findAllByUserId(USER_ID))
                    .thenReturn(Collections.emptyList());

            List<VariantHistoryItemDto> result =
                    variantService.getVariantHistory(GRADE, SUBJECT, 24);

            assertThat(result).isEmpty();
        }
    }

    // ==================== helpers ====================

    private VariantGenerateRequestDto buildRequest(TaskReq... taskReqs) {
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

    private VariantSubmitRequestDto submitRequest(Long variantId, Submit... submits) {
        VariantSubmitRequestDto request = new VariantSubmitRequestDto();
        request.setVariantId(variantId);
        List<VariantTaskSubmitDto> tasks = new ArrayList<>();
        for (Submit s : submits) {
            VariantTaskSubmitDto t = new VariantTaskSubmitDto();
            t.setExternalId(s.externalId());
            t.setUserAnswer(s.userAnswer());
            tasks.add(t);
        }
        request.setTasks(tasks);
        return request;
    }

    private TaskEntity taskEntity(Long id, String externalId) {
        return TaskEntity.builder()
                .id(id).externalId(externalId)
                .grade(GRADE).subject(SUBJECT).taskType("8")
                .formulation("Формулировка").taskText("Текст")
                .answer("42").source(SOURCE)
                .build();
    }

    private TaskEntity taskEntityWithAnswer(Long id, String externalId, String answer) {
        TaskEntity t = taskEntity(id, externalId);
        t.setAnswer(answer);
        return t;
    }

    private record TaskReq(String type, int count) {}
    private record Submit(String externalId, String userAnswer) {}
}