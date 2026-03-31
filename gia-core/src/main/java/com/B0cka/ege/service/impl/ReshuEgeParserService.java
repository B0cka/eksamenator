package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.cache.TaskExternalIdCache;
import com.B0cka.ege.component.cache.TaskIdCache;
import com.B0cka.ege.dto.request.RequestDto;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.service.AdminServiceLink;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReshuEgeParserService implements AdminServiceLink {

    @Value("${parser.service.path}")
    private String PARSER_SERVICE_PATH;

    @Value("${parser.service.path.controller.ege}")
    private String PARSER_SERVICE_PATH_CONTROLLER_EGE;

    @Value("${parser.service.path.controller.oge}")
    private String PARSER_SERVICE_PATH_CONTROLLER_OGE;

    private final WebClient webClient;
    private final TaskRepository taskRepository;
    private final TaskIdCache taskIdCache;
    private final TaskExternalIdCache taskExternalIdCache;

    @Async
    @Override
    public void parseAndSaveAsync(List<String> urls) {
        log.info("Начинаю парсинг {} ссылок...", urls.size());
        log.info("Ссылки {}", urls);

        try {
            ParserTarget parserTarget = detectParserTarget(urls);

            log.info("Определён parser target: {}, grade={}", parserTarget.path(), parserTarget.grade());

            List<TaskEntity> taskEntities = webClient.post()
                    .uri(PARSER_SERVICE_PATH + parserTarget.path())
                    .bodyValue(new RequestDto(urls))
                    .retrieve()
                    .bodyToFlux(TaskEntity.class)
                    .collectList()
                    .block();

            if (taskEntities == null || taskEntities.isEmpty()) {
                log.warn("Парсер вернул пустой список");
                return;
            }

            taskEntities.forEach(t -> {
                t.setGrade(parserTarget.grade());
                t.setQuestionHtml("");
            });

            Map<String, TaskEntity> uniqueTasks = taskEntities.stream()
                    .filter(Objects::nonNull)
                    .filter(t -> t.getExternalId() != null && !t.getExternalId().isBlank())
                    .collect(Collectors.toMap(
                            TaskEntity::getExternalId,
                            t -> t,
                            (existing, replacement) -> existing,
                            LinkedHashMap::new
                    ));

            List<String> externalIds = new ArrayList<>(uniqueTasks.keySet());

            List<TaskEntity> existingTasks = taskRepository.findAllByExternalIdIn(externalIds);

            Set<String> existingExternalIds = existingTasks.stream()
                    .map(TaskEntity::getExternalId)
                    .collect(Collectors.toSet());

            List<TaskEntity> newTasks = uniqueTasks.values().stream()
                    .filter(task -> !existingExternalIds.contains(task.getExternalId()))
                    .toList();

            log.info("Получено {} задач, после дедупликации {}, новых для сохранения {}",
                    taskEntities.size(), uniqueTasks.size(), newTasks.size());

            if (!newTasks.isEmpty()) {
                taskRepository.saveAll(newTasks);
            }

        } catch (Exception e) {
            log.error("Ошибка обработки парсинга", e);
        }

        log.info("Обновляю кэш...");
        taskIdCache.reg();
        log.info("Готово!");
    }

    private ParserTarget detectParserTarget(List<String> urls) {
        if (urls == null || urls.isEmpty()) {
            throw new IllegalArgumentException("Список ссылок пуст");
        }

        boolean hasEge = false;
        boolean hasOge = false;

        for (String url : urls) {
            if (url == null) continue;
            String lower = url.toLowerCase();

            if (lower.contains("-ege.") || lower.contains("ege.sdamgia") || lower.contains("/ege/")) {
                hasEge = true;
            }

            if (lower.contains("-oge.") || lower.contains("oge.sdamgia") || lower.contains("/oge/")) {
                hasOge = true;
            }
        }

        if (hasEge && hasOge) {
            throw new IllegalArgumentException("Нельзя смешивать ЕГЭ и ОГЭ ссылки в одном запросе");
        }

        if (hasEge) {
            return new ParserTarget(PARSER_SERVICE_PATH_CONTROLLER_EGE, 11L);
        }

        if (hasOge) {
            return new ParserTarget(PARSER_SERVICE_PATH_CONTROLLER_OGE, 9L);
        }

        throw new IllegalArgumentException("Не удалось определить тип ссылок: ЕГЭ или ОГЭ");
    }

    private record ParserTarget(String path, Long grade) {}
}