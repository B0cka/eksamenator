package com.B0cka.solver.service.impl;

import com.B0cka.common.dto.FipiImageDto;
import com.B0cka.common.dto.FipiImageKind;
import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.solver.client.FipiClient;
import com.B0cka.solver.component.BuildPromptComponent;
import com.B0cka.solver.component.ImageTranscriber;
import com.B0cka.solver.dto.BatchDto;
import com.B0cka.solver.service.AiBatchProcessor;
import com.B0cka.solver.service.AiProcessingStrategy;
import com.B0cka.solver.service.TaskSolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class BatchTaskSolver implements TaskSolver {

    private final BuildPromptComponent buildPromptComponent;
    private final FipiClient fipiClient;
    private final AiBatchProcessor aiBatchProcessor;
    private final ImageTranscriber imageTranscriber;

    @Value("${solver.images.dir:fipi-images}")
    private String imagesDir;

    @Override
    public List<FipiTaskDto> solveBatch(List<FipiTaskDto> tasks) {
        // 1. Расшифровываем формулы (только FORMULA, FIGURE игнорируем)
        List<FipiTaskDto> prepared = tasks.stream()
                .map(this::inlineFormulas)
                .toList();

        // 2. Решаем через AI-батч-процессор
        return aiBatchProcessor.process(prepared, new AiProcessingStrategy() {
            @Override
            public String buildPrompt(List<BatchDto> batch) {
                return buildPromptComponent.solverRouter(batch);
            }

            @Override
            public void postProcess(List<FipiTaskDto> tasks, List<BatchDto> aiResponse) {
                for (BatchDto aiDto : aiResponse) {
                    tasks.stream()
                            .filter(t -> t.getExternalId().equals(aiDto.getExternalId()))
                            .findFirst()
                            .ifPresent(original -> {
                                aiDto.setSubject(original.getSubject());
                                aiDto.setFormulation(original.getFormulation());
                                aiDto.setQuestions(original.getQuestions());
                                aiDto.setImages(original.getImages());
                                aiDto.setTaskText(original.getTaskText());
                                aiDto.setQuestionHtml(original.getQuestionHtml());
                            });
                }

                List<BatchDto> verified = fipiClient.verificationOfAnswers(aiResponse);
                Set<String> validIds = verified.stream()
                        .map(BatchDto::getExternalId)
                        .collect(Collectors.toSet());

                aiResponse.removeIf(dto -> !validIds.contains(dto.getExternalId()));
                log.info("Post-process: filtered down to {} valid answers", aiResponse.size());
            }

            @Override
            public void mergeResult(FipiTaskDto original, BatchDto aiResponse) {
                original.setAnswer(aiResponse.getAnswer());
                original.setSolutionHtml(aiResponse.getSolutionHtml());
                original.setFormulation(aiResponse.getFormulation());
                original.setQuestionHtml(aiResponse.getQuestionHtml());
            }
        });
    }

    @Override
    public List<FipiTaskDto> transcribeTasks(List<FipiTaskDto> tasks) {

        List<FipiTaskDto> prepared = tasks.stream()
                .map(this::inlineFormulas)
                .toList();

        log.info("Транскрибированно {} задач", prepared.size());

        return prepared;

    }

    /**
     * Расшифровывает изображения формул (только FORMULA) через Ollama VL
     * и вставляет результат в текст задания.
     *
     * FIGURE полностью игнорируется — это только для фронта.
     */
    private FipiTaskDto inlineFormulas(FipiTaskDto task) {
        String formulation = task.getFormulation();
        String questionHtml = task.getQuestionHtml();

        boolean hasFormulaMarkers =
                (formulation != null && formulation.contains("[РИС")) ||
                        (questionHtml != null && questionHtml.contains("<img"));

        if (!hasFormulaMarkers || task.getImages() == null) {
            return task;
        }

        // Парсим HTML для замены <img>
        Document doc = questionHtml != null ? Jsoup.parseBodyFragment(questionHtml) : null;
        Elements imgElements = doc != null ? doc.body().select("img") : new Elements();

        for (FipiImageDto img : task.getImages()) {
            // FIGURE полностью пропускаем — только фронт
            if (img.getKind() != FipiImageKind.FORMULA) {
                continue;
            }

            Path file = Paths.get(imagesDir).resolve(fileName(img.getUrl()));
            if (!Files.exists(file)) {
                log.warn("Formula image not found: {}", file);
                continue;
            }

            // Расшифровываем через Ollama VL
            String latex = imageTranscriber.transcribe(file);
            if (latex == null || latex.isBlank()) {
                log.warn("Failed to transcribe formula: {}", file);
                continue;
            }

            log.info("Formula transcribed for task {}: [РИС {}] -> '{}'",
                    task.getExternalId(), img.getPosition(), truncate(latex, 80));

            // Вставляем в formulation (плоский текст для модели)
            if (formulation != null) {
                formulation = formulation.replace(
                        "[РИС " + img.getPosition() + "]",
                        "$" + latex + "$"
                );
            }

            // Вставляем в questionHtml (заменяем <img> на <span>)
            if (doc != null) {
                int idx = img.getPosition() - 1;
                if (idx >= 0 && idx < imgElements.size()) {
                    Element imgEl = imgElements.get(idx);
                    imgEl.replaceWith(new org.jsoup.nodes.TextNode("$" + latex + "$"));
                }
            }
        }

        task.setFormulation(formulation);
        if (doc != null) {
            task.setQuestionHtml(doc.body().html());
        }

        return task;
    }

    private String fileName(String url) {
        if (url == null) return "";
        int i = url.lastIndexOf('/');
        return i >= 0 ? url.substring(i + 1) : url;
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "null";
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "...";
    }
}