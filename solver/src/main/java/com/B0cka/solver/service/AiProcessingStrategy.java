package com.B0cka.solver.service;

import com.B0cka.solver.dto.BatchDto;
import com.B0cka.solver.dto.TaskDto;

import java.util.List;

public interface AiProcessingStrategy {
    String buildPrompt(List<BatchDto> batch);
    void postProcess(List<TaskDto> tasks, List<BatchDto> aiResponse);
    void mergeResult(TaskDto original, BatchDto aiResponse);
}