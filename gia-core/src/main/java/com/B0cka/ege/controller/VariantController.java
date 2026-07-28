package com.B0cka.ege.controller;

import com.B0cka.ege.dto.request.variant.VariantGenerateRequestDto;
import com.B0cka.ege.dto.request.variant.VariantSubmitRequestDto;
import com.B0cka.ege.dto.response.VariantHistoryItemDto;
import com.B0cka.ege.dto.response.VariantResponseDto;
import com.B0cka.ege.dto.response.VariantResultDto;
import com.B0cka.ege.service.VariantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/variant")
@Tag(name = "Variant", description = "Генерация, отправка и получение пользовательских вариантов")
public class VariantController {

    private final VariantService variantService;

    @Operation(
            summary = "Сгенерировать вариант",
            description = """
                    Генерирует новый вариант по списку типов заданий и их количеству.

                    Поле grade:
                    - 9  = ОГЭ
                    - 11 = ЕГЭ

                    Поле subject:
                    - например rus

                    Поле tasks:
                    - список объектов, где:
                      - taskType — тип задания
                      - count — сколько задач этого типа нужно добавить

                    Пример запроса:
                    {
                      "grade": 11,
                      "subject": "rus",
                      "tasks": [
                        {
                          "count": 2,
                          "taskType": "2"
                        },
                        {
                          "count": 1,
                          "taskType": "5"
                        },
                        {
                          "count": 3,
                          "taskType": "8"
                        }
                      ]
                    }
                    """
    )
    @ApiResponse(
            responseCode = "200",
            description = "Вариант успешно сгенерирован",
            content = @Content(schema = @Schema(implementation = VariantResponseDto.class))
    )
    @PostMapping("/generate")
    public VariantResponseDto createVariant(
            @RequestBody VariantGenerateRequestDto request
    ) {
        return variantService.createVariant(request);
    }

    @Operation(
            summary = "Получить вариант по id",
            description = """
                    Возвращает уже сгенерированный вариант по его id.
                    Используется, если нужно повторно открыть или показать ранее созданный вариант.
                    """
    )
    @ApiResponse(
            responseCode = "200",
            description = "Вариант найден",
            content = @Content(schema = @Schema(implementation = VariantResponseDto.class))
    )
    @GetMapping("/{variantId}")
    public VariantResponseDto getVariantById(
            @Parameter(description = "Идентификатор варианта", example = "10")
            @PathVariable Long variantId
    ) {
        return variantService.getVariantById(variantId);
    }

    @Operation(
            summary = "Отправить решение варианта",
            description = """
                    Принимает результат решения варианта целиком.

                    variantId — идентификатор варианта.
                    tasks — список задач с флагом correct:
                    - externalId — внешний id задачи
                    - correct — правильно ли пользователь решил задачу

                    Пример:
                    {
                      "variantId": 10,
                      "tasks": [
                        {
                          "externalId": "45135",
                          "correct": true
                        },
                        {
                          "externalId": "50660",
                          "correct": false
                        }
                      ]
                    }

                    В ответе возвращается:
                    - variantId
                    - submissionId (идентификатор конкретной попытки)
                    - total / correct / wrong
                    - список результатов по задачам
                    """
    )
    @ApiResponse(
            responseCode = "200",
            description = "Результат варианта успешно сохранён",
            content = @Content(schema = @Schema(implementation = VariantResultDto.class))
    )
    @PostMapping("/submit")
    public VariantResultDto submitVariant(
            @RequestBody VariantSubmitRequestDto request
    ) {
        return variantService.submitVariant(request);
    }

    @Operation(
            summary = "Получить результат конкретной попытки",
            description = """
                    Возвращает результат конкретной попытки решения варианта.
                    Если один и тот же вариант решался несколько раз, у каждой попытки будет свой submissionId.
                    """
    )
    @ApiResponse(
            responseCode = "200",
            description = "Результат попытки найден",
            content = @Content(schema = @Schema(implementation = VariantResultDto.class))
    )
    @GetMapping("/submission/{submissionId}")
    public VariantResultDto getVariantResult(
            @Parameter(description = "Идентификатор попытки решения варианта", example = "5")
            @PathVariable Long submissionId
    ) {
        return variantService.getVariantResult(submissionId);
    }

    @Operation(
            summary = "Получить историю решённых вариантов",
            description = """
                    Возвращает историю попыток решения вариантов текущего пользователя.

                    Все параметры опциональны:
                    - grade: 9 или 11
                    - subject: например rus
                    - hours: за сколько последних часов вернуть историю (по умолчанию 24)

                    Пример:
                    /variant/history?grade=11&subject=rus&hours=24
                    """
    )
    @ApiResponse(
            responseCode = "200",
            description = "История вариантов успешно получена"
    )
    @GetMapping("/history")
    public List<VariantHistoryItemDto> getHistory(
            @Parameter(description = "Класс/уровень экзамена: 9 = ОГЭ, 11 = ЕГЭ", example = "11")
            @RequestParam(required = false) Long grade,

            @Parameter(description = "Предмет", example = "rus")
            @RequestParam(required = false) String subject,

            @Parameter(description = "Количество последних часов, за которые нужно вернуть историю", example = "24")
            @RequestParam(defaultValue = "24") Integer hours
    ) {
        return variantService.getVariantHistory(grade, subject, hours);
    }
}