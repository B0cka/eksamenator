package com.B0cka.ege.dto.request.variant;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "Запрос на генерацию варианта")
public class VariantGenerateRequestDto {

    @Schema(
            description = "Само меню выбора(ну по каким заданиям и их количествам я те вернуть то должен)",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private List<VariantTaskRequestDto> tasks;

    @Schema(
            description = "Класс/уровень экзамена: 9 для ОГЭ, 11 для ЕГЭ",
            example = "11",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private Long grade;

    @Schema(
            description = "Тег предмета",
            example = "rus",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private String subject;

    @Schema(description = "Источник задач (RESHU, FIPI). Если null — берём все",
            example = "RESHU")
    private String source;
}