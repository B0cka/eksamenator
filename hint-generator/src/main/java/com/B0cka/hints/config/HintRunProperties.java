package com.B0cka.hints.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;

/**
 * Параметры одного прогона, переопределяются из командной строки:
 * {@code --hints.run.limit=50 --hints.run.dry-run=false --hints.run.task-types=2,4}
 */
@Data
@Validated
@ConfigurationProperties(prefix = "hints.run")
public class HintRunProperties {

    /** Промпты пилота написаны под математику — другой предмет остановит прогон. */
    @NotBlank
    private String subject = "math";

    @Positive
    private int limit = 20;

    /** Пусто — все типы. */
    private List<String> taskTypes = new ArrayList<>();

    /** Задания с чертежами (FIGURE): модель картинку не видит, идут во вторую очередь. */
    private boolean skipFigures = true;

    /** true — модели вызываются, результат только в лог, в БД ничего не пишется. */
    private boolean dryRun = true;

    @NotBlank
    private String promptVersion = "v1";

    /**
     * Перегенерация после смены промптов: берёт задания по приоритету, даже если они уже обработаны
     * с тем же task_hash, и перезаписывает их подсказки, включая VERIFIED.
     */
    private boolean regenerate = false;
}
