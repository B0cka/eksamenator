package com.B0cka.ege.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VariantResponseDto {

    private List<TaskDto> taskDtos;
    private Long Id;

}
