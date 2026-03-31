package com.B0cka.ege.service;

import com.B0cka.ege.dto.request.variant.VariantGenerateRequestDto;
import com.B0cka.ege.dto.request.variant.VariantSubmitRequestDto;
import com.B0cka.ege.dto.response.VariantHistoryItemDto;
import com.B0cka.ege.dto.response.VariantResponseDto;
import com.B0cka.ege.dto.response.VariantResultDto;

import java.util.List;

public interface VariantService {

    VariantResponseDto getVariantById(Long variantId);

    VariantResponseDto createVariant(VariantGenerateRequestDto variantGenerateRequestDto);

    VariantResultDto submitVariant(VariantSubmitRequestDto request);

    VariantResultDto getVariantResult(Long submissionId);

    List<VariantHistoryItemDto> getVariantHistory(Long grade, String subject, Integer hours);
}