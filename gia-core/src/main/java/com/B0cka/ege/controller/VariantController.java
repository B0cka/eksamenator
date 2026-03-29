package com.B0cka.ege.controller;

import com.B0cka.ege.dto.VariantGenerateRequestDto;
import com.B0cka.ege.dto.VariantResponseDto;
import com.B0cka.ege.service.VariantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/variant")
@Tag(name = "Variant", description = "Генерация пользовательских вариантов")
public class VariantController {

    private final VariantService variantService;

    @Operation(
            summary = "Сгенерировать вариант",
            description = """
                    Генерирует вариант по списку типов заданий и их количеству.
                    
                    Поле grade:
                    - 9  = ОГЭ
                    - 11 = ЕГЭ
                    
                    Поле subject:
                    - например rus
                    
                    Поле tasks:
                    - список объектов, где taskType — тип задания,
                      count — сколько задач этого типа нужно добавить в вариант.
                      
                      вот тебе пример, чтобы затестил и увидел ручками:
                      
                      {
                        "grade": 11,
                        "subject": "rus",
                        "tasks": [
                          {
                            "taskNumber": 2,
                            "taskType": "2"
                          },
                          {
                            "taskNumber": 1,
                            "taskType": "5"
                          },
                          {
                            "taskNumber": 3,
                            "taskType": "8"
                          }
                        ]
                      }
                      
                      :)
                    """
    )
    @ApiResponse(
            responseCode = "200",
            description = "Вариант успешно сгенерирован",
            content = @Content(schema = @Schema(implementation = VariantResponseDto.class))
    )
    @PostMapping("/generate")
    public VariantResponseDto createVariant(@RequestBody VariantGenerateRequestDto variantGenerateRequestDto) {
        return variantService.createVariant(variantGenerateRequestDto);
    }
}