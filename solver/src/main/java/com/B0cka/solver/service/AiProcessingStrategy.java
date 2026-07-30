package com.B0cka.solver.service;

import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.solver.dto.BatchDto;

import java.util.List;

public interface AiProcessingStrategy {
    String buildPrompt(List<BatchDto> batch);
    void postProcess(List<FipiTaskDto> tasks, List<BatchDto> aiResponse);
    void mergeResult(FipiTaskDto original, BatchDto aiResponse);
}