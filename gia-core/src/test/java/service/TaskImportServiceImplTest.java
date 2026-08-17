package service;

import com.B0cka.ege.component.cache.TaskIdCache;
import com.B0cka.ege.component.normalizer.QuestionsNormalizer;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.service.ImageImportService;
import com.B0cka.ege.service.impl.TaskImportServiceImpl;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("TaskImportServiceImpl — тесты на реальном датасете ФИПИ")
@MockitoSettings(strictness = Strictness.LENIENT)
public class TaskImportServiceImplTest {

    @Mock private TaskRepository taskRepository;
    @Mock private TaskIdCache taskIdCache;
    @Mock private QuestionsNormalizer questionsNormalizer;
    @Mock private ImageImportService imageImportService;

    @InjectMocks
    private TaskImportServiceImpl taskService;

    private List<TaskEntity> realTasks;

    @BeforeEach
    void setUp() throws IOException {

        ObjectMapper mapper = new ObjectMapper();
        ClassPathResource resource = new ClassPathResource("testdata/fipi-tasks-sample.json");
        realTasks = mapper.readValue(resource.getInputStream(), new TypeReference<List<TaskEntity>>() {});

        when(questionsNormalizer.normalize(anyString(), anyString(), anyString()))
                .thenAnswer(inv -> inv.getArgument(0));

        when(imageImportService.getPublicUrl("fipi_c9803c9140d4077a92a8.png"))
                .thenReturn("https://api.eksamenator.ru/fipi-images/swaga-images/fipi_c9803c9140d4077a92a8.png");
    }

    @Test
    @DisplayName("🎯 Реальный кейс: MathML не сломан, картинка заменена на S3 URL")
    void import_real_fipi_task_with_mathml_and_figure() {
        int result = taskService.importTasksFromJson(realTasks);

        assertThat(result).isEqualTo(2);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TaskEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(taskRepository).saveAll(captor.capture());

        List<TaskEntity> saved = captor.getValue();
        TaskEntity triangleTask = saved.stream()
                .filter(t -> "A33A46".equals(t.getExternalId()))
                .findFirst().orElseThrow();

        assertThat(triangleTask.getQuestionHtml())
                .contains("<math>")
                .contains("<mstyle displaystyle=\"true\">")
                .contains("<semantics>")
                .contains("<mrow> <mi>A</mi><mi>B</mi><mi>C</mi> </mrow>")
                .contains("<mi>cos</mi><mi>A</mi>");

        assertThat(triangleTask.getQuestionHtml())
                .contains("src=\"https://api.eksamenator.ru/fipi-images/swaga-images/fipi_c9803c9140d4077a92a8.png\"")
                .doesNotContain("/fipi-images/fipi_c9803c9140d4077a92a8.png");
        assertThat(triangleTask.getImages()).hasSize(1);
        assertThat(triangleTask.getImages().get(0).getUrl())
                .isEqualTo("https://api.eksamenator.ru/fipi-images/swaga-images/fipi_c9803c9140d4077a92a8.png");
        assertThat(triangleTask.getImages().get(0).getId()).isNull();
    }

    @Test
    @DisplayName("🎯 Задача без картинок — не падает, не трогает HTML")
    void import_real_fipi_task_without_images() {
        taskService.importTasksFromJson(realTasks);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TaskEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(taskRepository).saveAll(captor.capture());

        TaskEntity shooterTask = captor.getValue().stream()
                .filter(t -> "151689".equals(t.getExternalId()))
                .findFirst().orElseThrow();

        assertThat(shooterTask.getQuestionHtml())
                .contains("Стрелок стреляет по одному разу в каждую из четырёх мишеней");

        verify(imageImportService, times(2)).getPublicUrl("fipi_c9803c9140d4077a92a8.png");

        verify(imageImportService, never()).getPublicUrl(argThat(arg -> !arg.equals("fipi_c9803c9140d4077a92a8.png")));
    }
    @Test
    @DisplayName("🎯 id всех задач и картинок сброшены в null перед сохранением")
    void all_ids_are_nulled_before_save() {

        taskService.importTasksFromJson(realTasks);


        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TaskEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(taskRepository).saveAll(captor.capture());

        for (TaskEntity t : captor.getValue()) {
            assertThat(t.getId()).isNull();
            if (t.getImages() != null) {
                for (var img : t.getImages()) {
                    assertThat(img.getId()).isNull();
                }
            }
        }
    }

    @Test
    @DisplayName("🎯 questionsNormalizer вызван для каждой задачи с правильными параметрами")
    void questions_normalizer_called_with_correct_params() {

        taskService.importTasksFromJson(realTasks);

        verify(questionsNormalizer).normalize(anyString(), eq("1"), eq("math"));
        verify(questionsNormalizer).normalize(anyString(), eq("5"), eq("math"));
    }

    @Test
    @DisplayName("🎯 После импорта вызывается cache.reg() для обновления кэша ID")
    void cache_is_regenerated_after_import() {
        taskService.importTasksFromJson(realTasks);
        verify(taskIdCache).reg();
    }

    @Test
    @DisplayName("🎯 Пустой и null списки не ломают импорт")
    void null_and_empty_lists_handled_gracefully() {
        assertThat(taskService.importTasksFromJson(null)).isZero();
        assertThat(taskService.importTasksFromJson(List.of())).isZero();

        verify(taskRepository, never()).saveAll(any());
        verify(taskIdCache, never()).reg();
    }
}