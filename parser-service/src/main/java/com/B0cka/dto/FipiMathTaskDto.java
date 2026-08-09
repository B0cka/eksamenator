package com.B0cka.dto;

import com.B0cka.common.dto.FipiTaskDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Задание по математике из открытого банка ФИПИ.
 *
 * В отличие от русского языка, в математике текст без картинок бесполезен:
 * формулы — картинки, а в геометрии/графиках картинка (чертёж на клетках,
 * график функции) и есть суть задания. Поэтому DTO несёт:
 *  - formulation — плоский текст, где каждая картинка заменена маркером [РИС N];
 *  - contentHtml — очищенный HTML задания; src картинок указывают на локальные
 *    копии (если зеркалирование прошло), можно рендерить как есть;
 *  - images — картинки с метаданными: images.get(i) соответствует маркеру
 *    [РИС i+1]; kind=FIGURE означает «чертёж, обязателен к показу».
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FipiMathTaskDto {

    private Long grade;
    private String subject;

    /** GUID задания в банке ФИПИ (id блока q{GUID} без префикса q) */
    private String externalId;

    /** Плоский текст задания, картинки заменены маркерами [РИС N] */
    private String formulation;

    /** Очищенный HTML содержимого задания, src картинок — рабочие URL */
    private String contentHtml;

    /** Картинки в порядке появления в тексте; i-я соответствует маркеру [РИС i+1] */
    private List<FipiTaskImageDto> images;

    /** Варианты ответа (только для MULTI_CHOICE), нумерованный список строкой */
    private String options;

    /** Тип ответа, определённый по форме checkform{externalId} */
    private FipiAnswerType answerType;

    /** Сырой текст div.hint (КЭС, метки банка) — пригодится для классификации по темам */
    private String hint;

    /** Коды КЭС, выдернутые из hint по паттерну N.N[.N], через запятую. Best-effort */
    private String kes;

    private String taskType;
    private String source;

    /** Есть ли в задании чертёж/график, без которого оно нечитабельно */
    public boolean hasFigure() {
        return images != null && images.stream()
                .anyMatch(i -> i.getKind() == FipiImageKind.FIGURE);
    }

    /**
     * Мост в существующий конвейер (TaskDto -> сохранение в БД).
     *
     * TODO ЗАГЛУШКА: в TaskDto сейчас нет полей под contentHtml и images,
     *  а без картинок математическое задание нечитабельно. Варианты:
     *  1) добавить в TaskDto поля contentHtml/images (JSON-совместимо, остальные
     *     парсеры просто оставят их null);
     *  2) хранить картинки отдельной таблицей (external_id, idx, url, kind)
     *     и слать их отдельным запросом.
     *  Пока маппится только текстовая часть.
     */
    public FipiTaskDto toTaskDto() {
        return FipiTaskDto.builder()
                .grade(grade)
                .subject(subject)
                .externalId(externalId)
                .formulation(formulation == null ? "" : formulation)
                .taskText("")
                .questions(options == null ? "" : options)
                // банк ФИПИ не отдаёт ответы в HTML — проверка только через
                // форму checkform{externalId} (см. FipiAnswerCheckServiceImpl)
                .answer(null)
                .taskType(taskType)
                .solutionHtml(null)
                .source(source)
                .build();
    }
}