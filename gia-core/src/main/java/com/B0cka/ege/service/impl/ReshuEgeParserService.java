package com.B0cka.ege.service.impl;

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
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
                 taskRepository.saveAll(taskEntities);
                Thread.sleep(1500);
            } catch (Exception e) {
                log.error("Ошибка обработки");
            }

        log.info("Обновляю кэш...");
        taskIdCache.reg();
        log.info("Готово!");
    }

}