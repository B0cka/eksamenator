package com.B0cka.solver.service.impl;

import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.solver.client.AiClient;
import com.B0cka.solver.client.FipiClient;
import com.B0cka.solver.component.BatchMapper;
import com.B0cka.solver.component.BuildPromptComponent;
import com.B0cka.solver.dto.BatchDto;
import com.B0cka.solver.service.AiBatchProcessor;
import com.B0cka.solver.service.AiProcessingStrategy;
import com.B0cka.solver.service.TaskClassifier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class TaskClassifierImpl implements TaskClassifier {

    private final AiClient aiClient;
    private final BatchMapper batchMapper;
    private final BuildPromptComponent buildPromptComponent;
    private final FipiClient fipiClient;
    private final AiBatchProcessor aiBatchProcessor;

    @Override
    public List<FipiTaskDto> classifier(List<FipiTaskDto> tasks) {
        return aiBatchProcessor.process(tasks, new AiProcessingStrategy() {
            @Override
            public String buildPrompt(List<BatchDto> batch) {
                return buildPromptComponent.buildClassifierPrompt(batch);
            }

            @Override
            public void postProcess(List<FipiTaskDto> tasks, List<BatchDto> aiResponse) {
            }

            @Override
            public void mergeResult(FipiTaskDto original, BatchDto aiResponse) {

                original.setTaskType(String.valueOf(aiResponse.getTaskType()));
            }
        });
    }


}
