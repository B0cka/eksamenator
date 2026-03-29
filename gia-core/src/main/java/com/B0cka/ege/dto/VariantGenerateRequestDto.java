package com.B0cka.ege.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class VariantGenerateRequestDto {

    private List<VariantTaskRequestDto> tasks;
    private Long grade;
    private String subject;

}
