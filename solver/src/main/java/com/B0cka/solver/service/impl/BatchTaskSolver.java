package com.B0cka.solver.service.impl;

import com.B0cka.solver.client.AiClient;
import com.B0cka.solver.client.FipiClient;
import com.B0cka.solver.component.BatchMapper;
import com.B0cka.solver.component.BuildPromptComponent;
import com.B0cka.solver.dto.BatchDto;
import com.B0cka.solver.dto.TaskDto;
import com.B0cka.solver.service.AiBatchProcessor;
import com.B0cka.solver.service.AiProcessingStrategy;
import com.B0cka.solver.service.TaskSolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;


@Slf4j
@Service
@RequiredArgsConstructor
public class BatchTaskSolver implements TaskSolver {

    private final AiClient aiClient;
    private final BatchMapper batchMapper;
    private final BuildPromptComponent buildPromptComponent;
    private final FipiClient fipiClient;
    private final AiBatchProcessor aiBatchProcessor;

    @Override
    public List<TaskDto> solveBatch(List<TaskDto> tasks) {
        return aiBatchProcessor.process(tasks, new AiProcessingStrategy() {
            @Override
            public String buildPrompt(List<BatchDto> batch) {

                return buildPromptComponent.buildSolverPrompt(batch);
            }

            @Override
            public void postProcess(List<TaskDto> tasks, List<BatchDto> aiResponse) {
                List<BatchDto> verified = fipiClient.verificationOfAnswers(aiResponse);

                Set<String> validIds = verified.stream()
                        .map(BatchDto::getExternalId)
                        .collect(Collectors.toSet());

                aiResponse.removeIf(dto -> !validIds.contains(dto.getExternalId()));

                log.info("Post-process: filtered down to {} valid answers", aiResponse.size());
            }

            @Override
            public void mergeResult(TaskDto original, BatchDto aiResponse) {
                original.setAnswer(aiResponse.getAnswer());
                original.setSolutionHtml(aiResponse.getSolutionHtml());
            }
        });
    }


}