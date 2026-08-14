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

    @Value("${solver.images.dir:fipi-images}")
    private String imagesDir;
    private final ImageTranscriber imageTranscriber;

    @Override
    public List<FipiTaskDto> solveBatch(List<FipiTaskDto> tasks) {
        List<FipiTaskDto> prepared = tasks.stream().map(this::inlineFormulas).toList();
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
                original.setFormulation(aiResponse.getFormulation());      // ← добавить
                original.setQuestionHtml(aiResponse.getQuestionHtml());
            }
        });
    }


    private FipiTaskDto inlineFormulas(FipiTaskDto task) {
        String formulation = task.getFormulation();
        String questionHtml = task.getQuestionHtml();

        if ((formulation == null || !formulation.contains("[РИС"))
                && (questionHtml == null || !questionHtml.contains("<img"))) {
            return task;
        }

        if (task.getImages() == null) return task;

        // Парсим HTML для замены <img> тегов
        Document doc = questionHtml != null ? Jsoup.parseBodyFragment(questionHtml) : null;
        Elements imgElements = doc != null ? doc.body().select("img") : new Elements();

        for (FipiImageDto img : task.getImages()) {
            if (img.getKind() != FipiImageKind.FORMULA) continue;

            Path file = Paths.get(imagesDir).resolve(fileName(img.getUrl()));
            if (!Files.exists(file)) {
                log.warn("Картинка не найдена на диске: {}", file);
                continue;
            }

            String text = imageTranscriber.transcribe(file);
            if (text != null) {
                // Мутация formulation
                if (formulation != null) {
                    formulation = formulation.replace("[РИС " + img.getPosition() + "]", text);
                }

                // Мутация questionHtml — заменяем N-й <img> на <span>
                int idx = img.getPosition() - 1; // position starts from 1
                if (idx >= 0 && idx < imgElements.size()) {
                    Element imgEl = imgElements.get(idx);
                    imgEl.replaceWith(new org.jsoup.nodes.Element("span")
                            .addClass("ocr-formula")
                            .text(text));
                }
            }
        }

        task.setFormulation(formulation);
        if (doc != null) {
            task.setQuestionHtml(doc.body().html());
        }

        log.info("FORMULATION - {}", formulation);
        return task;
    }

    private String fileName(String url) {
        if (url == null) return "";
        int i = url.lastIndexOf('/');
        return i >= 0 ? url.substring(i + 1) : url;
    }

}