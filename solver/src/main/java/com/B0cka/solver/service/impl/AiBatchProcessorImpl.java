package com.B0cka.solver.service.impl;

import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.solver.client.AiClient;
import com.B0cka.solver.component.BatchMapper;
import com.B0cka.solver.config.BatchProperties;
import com.B0cka.solver.dto.BatchDto;
import com.B0cka.solver.service.AiBatchProcessor;
import com.B0cka.solver.service.AiProcessingStrategy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;


@Service
@Slf4j
@RequiredArgsConstructor
public class AiBatchProcessorImpl implements AiBatchProcessor {

    private final AiClient aiClient;
    private final BatchMapper batchMapper;
    private final BatchProperties batchProperties;

    @Override
    public List<FipiTaskDto> process(List<FipiTaskDto> tasks, AiProcessingStrategy strategy) {
        if (tasks == null || tasks.isEmpty()) return List.of();

        List<List<FipiTaskDto>> batches = distributeTasks(tasks);
        List<FipiTaskDto> results = new ArrayList<>(tasks.size());

        for (int i = 0; i < batches.size(); i++) {
            processSingleBatch(batches.get(i), i + 1, batches.size(), results, strategy);
        }
        return results;
    }

    private void processSingleBatch(List<FipiTaskDto> batch, int index, int total,
                                    List<FipiTaskDto> results, AiProcessingStrategy strategy) {
        try {
            List<BatchDto> batchDtos = batch.stream().map(batchMapper::toDto).toList();
            String prompt = strategy.buildPrompt(batchDtos);
            List<BatchDto> aiAnswers = aiClient.send(prompt);

            if (aiAnswers.isEmpty()) {
                log.warn("Batch #{}/{}: AI returned no answers", index, total);
                return;
            }

            strategy.postProcess(batch, aiAnswers);
            mergeResults(batch, aiAnswers, strategy);
            results.addAll(batch);
            log.info("✅ Batch #{}/{} completed: {} tasks", index, total, batch.size());

        } catch (Exception e) {
            log.error("❌ Batch #{}/{} failed: {}", index, total, e.getMessage(), e);
        }
    }

    private void mergeResults(List<FipiTaskDto> originals, List<BatchDto> responses,
                              AiProcessingStrategy strategy) {
        Map<String, BatchDto> byId = responses.stream()
                .filter(b -> b.getExternalId() != null)
                .collect(Collectors.toMap(BatchDto::getExternalId, Function.identity()));

        for (FipiTaskDto original : originals) {
            BatchDto response = byId.get(original.getExternalId());
            if (response != null) {
                strategy.mergeResult(original, response);
            }
        }
    }

    @Override
    public List<List<FipiTaskDto>> distributeTasks(List<FipiTaskDto> tasks) {
        long maxInputTokens = (long) (batchProperties.getMaxContextTokens()
                * batchProperties.getInputTokensRatio())
                - batchProperties.getPromptOverheadTokens();

        if (maxInputTokens <= 0) {
            log.error("Token budget too small! max-context-tokens={} - overhead={} <= 0",
                    batchProperties.getMaxContextTokens(),
                    batchProperties.getPromptOverheadTokens());
            maxInputTokens = 4000;
        }

        log.info("Distributing {} tasks: budget={} tokens, maxTasks/batch={}",
                tasks.size(), maxInputTokens, batchProperties.getMaxTasksPerBatch());

        List<List<FipiTaskDto>> batches = new ArrayList<>();
        List<FipiTaskDto> current = new ArrayList<>();
        long currentTokens = 0;

        for (FipiTaskDto task : tasks) {
            long taskTokens = estimateTokens(task);

            if (taskTokens > maxInputTokens) {
                log.warn("⚠️ Task {} alone exceeds budget ({} > {}), own batch",
                        task.getExternalId(), taskTokens, maxInputTokens);
                if (!current.isEmpty()) {
                    batches.add(current);
                    current = new ArrayList<>();
                    currentTokens = 0;
                }
                batches.add(new ArrayList<>(List.of(task)));
                continue;
            }

            boolean exceedsTokens = currentTokens + taskTokens > maxInputTokens;
            boolean exceedsCount = current.size() >= batchProperties.getMaxTasksPerBatch();

            if (exceedsTokens || exceedsCount) {
                log.debug("Closing batch: {} tasks, ~{} tokens (reason: {})",
                        current.size(), currentTokens,
                        exceedsTokens ? "tokens" : "count");
                batches.add(current);
                current = new ArrayList<>();
                currentTokens = 0;
            }

            current.add(task);
            currentTokens += taskTokens;
        }

        if (!current.isEmpty()) {
            batches.add(current);
        }

        log.info("Created {} batches for {} tasks", batches.size(), tasks.size());
        return batches;
    }

    @Override
    public int safeLen(String s) {
        return s == null ? 0 : s.length();
    }

    private long estimateTokens(FipiTaskDto task) {
        int chars = safeLen(task.getFormulation())
                + safeLen(task.getTaskText())
                + safeLen(task.getQuestions())
                + 3;
        return (long) Math.ceil(chars / batchProperties.getCharsPerToken());
    }
}