package com.B0cka.ege.dto.request.variant;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Запрос на выбор задач определённого типа для варианта")
public class VariantTaskRequestDto {

    @Schema(
            description = "Количество задач данного типа, которое нужно включить в вариант",
            example = "3",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private Integer count;

    @Schema(
            description = "Тип задания",
            example = "8",
            requiredMode = Schema.RequiredMode.REQUIRED
    )
    private String taskType;
}