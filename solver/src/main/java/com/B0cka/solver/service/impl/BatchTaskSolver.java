package com.B0cka.solver.service.impl;

import com.B0cka.solver.client.FipiClient;
import com.B0cka.solver.client.aiClient;
import com.B0cka.solver.component.BatchMapper;
import com.B0cka.solver.component.BuildPromptComponent;
import com.B0cka.solver.dto.BatchDto;
import com.B0cka.solver.dto.TaskDto;
import com.B0cka.solver.service.TaskSolver;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class BatchTaskSolver implements TaskSolver {

    private final aiClient aiClient;
    private final BatchMapper batchMapper;
    private final BuildPromptComponent buildPromptComponent;
    private final FipiClient fipiClient;

    private final long MAX_CONTEXT_TOKENS = 65_536;

    private final double INPUT_TOKENS_RATIO = 0.5;

    @Override
    public List<TaskDto> solveBatch(List<TaskDto> tasks) {
        var taskBatches = distributeTasks(tasks);
        var results = new ArrayList<TaskDto>();

        for (var taskBatch : taskBatches) {
            // 1. Маппинг TaskDto → BatchDto
            var batchDtos = taskBatch.stream()
                    .map(batchMapper::toDto)
                    .toList();

            try {

                String prompt = buildPromptComponent.createPrompt(batchDtos);

                // 3. Запрос к AI
                List<BatchDto> aiAnswers = aiClient.send(prompt);

                // 4. Валидация через ФИПИ
                List<BatchDto> verified = fipiClient.verificationOfAnswers(aiAnswers);

                // 5. Обогащаем исходные TaskDto ответами
                for (int i = 0; i < taskBatch.size(); i++) {
                    var original = taskBatch.get(i);
                    var solved = verified.get(i);

                    original.setAnswer(solved.getAnswer());
                    original.setTaskType(String.valueOf(solved.getTaskType()));
                    original.setSolutionHtml(solved.getSolutionHtml());
                    // Можно добавить поле: original.setAiReasoning(solved.getReasoning());
                }

                results.addAll(taskBatch);

            } catch (Exception e) {
                log.error("Failed to solve batch of {} tasks", taskBatch.size(), e);
                // Стратегия: добавить в "failed" список для ретрая или просто пропустить
            }
        }

        return results;
    }


    private List<List<TaskDto>> distributeTasks(List<TaskDto> taskDtos) {
        long maxInputTokens = (long) (MAX_CONTEXT_TOKENS * INPUT_TOKENS_RATIO);

        List<List<TaskDto>> batches = new ArrayList<>();
        List<TaskDto> currentBatch = new ArrayList<>();
        long currentTokens = 0;

        for (TaskDto task : taskDtos) {
            long taskTokens = estimateTokens(task);

            if (currentTokens + taskTokens > maxInputTokens) {
                batches.add(currentBatch);
                currentBatch = new ArrayList<>();
                currentTokens = 0;
            }

            currentBatch.add(task);
            currentTokens += taskTokens;
        }

        if (!currentBatch.isEmpty()) {
            batches.add(currentBatch);
        }

        return batches;
    }

    private long estimateTokens(TaskDto task) {
        String content = task.getFormulation() + " " +
                task.getTaskText() + " " +
                task.getQuestions();
        return (long) Math.ceil(content.length() / 4.0);
    }

}