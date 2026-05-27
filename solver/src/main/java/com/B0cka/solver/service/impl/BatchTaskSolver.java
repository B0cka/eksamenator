package com.B0cka.solver.service.impl;

import com.B0cka.solver.client.AiClient;
import com.B0cka.solver.client.FipiClient;
import com.B0cka.solver.component.BatchMapper;
import com.B0cka.solver.component.BuildPromptComponent;
import com.B0cka.solver.config.BatchProperties;
import com.B0cka.solver.dto.BatchDto;
import com.B0cka.solver.dto.TaskDto;
import com.B0cka.solver.service.TaskSolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class BatchTaskSolver implements TaskSolver {

    private final AiClient aiClient;
    private final BatchMapper batchMapper;
    private final BuildPromptComponent buildPromptComponent;
    private final FipiClient fipiClient;
    private final BatchProperties batchProperties;

    @Override
    public List<TaskDto> solveBatch(List<TaskDto> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            log.info("No tasks to solve");
            return List.of();
        }

        Instant totalStart = Instant.now();
        log.info("Started solving {} tasks", tasks.size());

        List<List<TaskDto>> taskBatches = distributeTasks(tasks);
        List<TaskDto> results = new ArrayList<>(tasks.size());

        for (int i = 0; i < taskBatches.size(); i++) {
            processBatch(taskBatches.get(i), i + 1, taskBatches.size(), results);
        }

        long totalMs = Duration.between(totalStart, Instant.now()).toMillis();
        log.info("ALL DONE: processed {}/{} tasks in {} ms (avg {} ms/task, {} batches)",
                results.size(), tasks.size(), totalMs,
                results.isEmpty() ? 0 : totalMs / results.size(),
                taskBatches.size());

        return results;
    }

    private void processBatch(List<TaskDto> batch, int index, int total, List<TaskDto> results) {
        Instant batchStart = Instant.now();
        List<String> previewIds = batch.stream()
                .map(TaskDto::getExternalId)
                .limit(3)
                .toList();
        log.info("Batch #{}/{}: {} tasks, ids: {}...", index, total, batch.size(), previewIds);

        try {
            List<BatchDto> batchDtos = batch.stream().map(batchMapper::toDto).toList();
            String prompt = buildPromptComponent.createPrompt(batchDtos);

            Instant aiStart = Instant.now();
            List<BatchDto> aiAnswers = aiClient.send(prompt);
            long aiMs = Duration.between(aiStart, Instant.now()).toMillis();
            log.info("AI time: {} ms → got {} answers for {} tasks", aiMs, aiAnswers.size(), batch.size());

            if (aiAnswers.isEmpty()) {
                log.warn("Batch #{}: AI returned no answers, skipping", index);
                return;
            }

            List<BatchDto> verified = fipiClient.verificationOfAnswers(aiAnswers);
            mergeResults(batch, verified, index);
            results.addAll(batch);

        } catch (Exception e) {
            log.error("Batch #{} failed: {} tasks", index, batch.size(), e);
        } finally {
            long batchMs = Duration.between(batchStart, Instant.now()).toMillis();
            log.info("Batch #{} completed in {} ms", index, batchMs);
        }
    }

    private void mergeResults(List<TaskDto> originals, List<BatchDto> verified, int batchIndex) {
        Map<String, BatchDto> byId = verified.stream()
                .filter(b -> b.getExternalId() != null)
                .collect(Collectors.toMap(
                        BatchDto::getExternalId,
                        Function.identity(),
                        (a, b) -> {
                            log.warn("Duplicate externalId={} in AI response, keeping first", a.getExternalId());
                            return a;
                        }));

        int matched = 0;
        for (TaskDto original : originals) {
            BatchDto solved = byId.get(original.getExternalId());
            if (solved == null) {
                log.warn("Batch #{}: no answer for task {}", batchIndex, original.getExternalId());
                continue;
            }
            original.setAnswer(solved.getAnswer());
            original.setTaskType(solved.getTaskType() == null ? null : String.valueOf(solved.getTaskType()));
            original.setSolutionHtml(solved.getSolutionHtml());
            matched++;
        }
        if (matched < originals.size()) {
            log.warn("Batch #{}: matched {}/{} tasks", batchIndex, matched, originals.size());
        }
    }

    private static final int PROMPT_OVERHEAD_TOKENS = 3000;
    private static final int MAX_TASKS_PER_BATCH = 5;

    private List<List<TaskDto>> distributeTasks(List<TaskDto> tasks) {

        long maxInputTokens = (long) (batchProperties.getMaxContextTokens()
                * batchProperties.getInputTokensRatio()) - PROMPT_OVERHEAD_TOKENS;

        if (maxInputTokens <= 0) {
            log.error("Token budget too small! max-context-tokens={} - overhead={} <= 0",
                    batchProperties.getMaxContextTokens(), PROMPT_OVERHEAD_TOKENS);
            maxInputTokens = 4000; // фоллбэк
        }

        log.info("Distributing {} tasks: budget={} tokens, overhead={}, maxTasks/batch={}",
                tasks.size(), maxInputTokens, PROMPT_OVERHEAD_TOKENS, MAX_TASKS_PER_BATCH);

        List<List<TaskDto>> batches = new ArrayList<>();
        List<TaskDto> current = new ArrayList<>();
        long currentTokens = 0;

        for (TaskDto task : tasks) {
            long taskTokens = estimateTokens(task);

            if (taskTokens > maxInputTokens) {
                log.warn("⚠Task {} alone exceeds budget ({} > {}), own batch",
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
            boolean exceedsCount = current.size() >= MAX_TASKS_PER_BATCH;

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
    private long estimateTokens(TaskDto task) {
        int chars = safeLen(task.getFormulation())
                + safeLen(task.getTaskText())
                + safeLen(task.getQuestions())
                + 3; // пробелы
        return (long) Math.ceil(chars / batchProperties.getCharsPerToken());
    }

    private int safeLen(String s) {
        return s == null ? 0 : s.length();
    }
}