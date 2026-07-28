package com.B0cka.ege.dto.request.variant;

import lombok.Data;

import java.util.List;

@Data
public class VariantSubmitRequestDto {

    private Long variantId;
    private List<VariantTaskSubmitDto> tasks;
}