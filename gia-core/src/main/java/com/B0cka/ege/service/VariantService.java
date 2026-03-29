package com.B0cka.ege.service;

import com.B0cka.ege.dto.VariantGenerateRequestDto;
import com.B0cka.ege.dto.VariantResponseDto;

public interface VariantService {

    VariantResponseDto createVariant(VariantGenerateRequestDto variantGenerateRequestDto);

}
