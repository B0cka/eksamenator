package com.B0cka.ege.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Ответ на запрос генерации варианта")
public class VariantResponseDto {

    @Schema(
            description = "Идентификатор сохранённого варианта",
            example = "6"
    )
    private Long id;

    @Schema(
            description = "Список задач, вошедших в вариант"
    )
    private List<TaskDto> taskDtos;
}