package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.TaskExternalIdCache;
import com.B0cka.ege.component.TaskIdCache;
import com.B0cka.ege.dto.RequestDto;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.service.AdminServiceLink;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReshuEgeParserService implements AdminServiceLink {

    @Value("${parser.service.path}")
    private String PARSER_SERVICE_PATH;

    @Value("${parser.service.path.controller}")
    private String PARSER_SERVICE_PATH_CONTROLLER;

    private final WebClient webClient;


    private final TaskRepository taskRepository;
    private final TaskIdCache taskIdCache;
    private final TaskExternalIdCache taskExternalIdCache;

    private static final Pattern TYPE_PATTERN = Pattern.compile("Тип[\\s\\u00A0]+(\\d+)");

    @Async
    @Override
    public void parseAndSaveAsync(List<String> urls) {
        log.info("Начинаю парсинг {} ссылок...", urls.size());

            log.info("Ссылки {}",urls);

            try {
                List<TaskEntity> taskEntities = webClient.post()
                        .uri(PARSER_SERVICE_PATH + PARSER_SERVICE_PATH_CONTROLLER)
                        .bodyValue(new RequestDto(urls))
                        .retrieve()
                        .bodyToFlux(TaskEntity.class)
                        .collectList()
                        .block();

                if (taskEntities == null || taskEntities.isEmpty()) {
                    log.warn("Парсер вернул пустой список");
                    return;
                }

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
                Thread.sleep(1500);
            } catch (Exception e) {
                log.error("Ошибка обработки");
            }

        log.info("Обновляю кэш...");
        taskIdCache.reg();
        log.info("Готово!");
    }

}