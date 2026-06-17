package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.mapper.TaskDtoMapper;
import com.B0cka.ege.dto.request.FipiLoadRequestDto;
import com.B0cka.ege.dto.response.TaskDto;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.service.FipiPipelineService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class FipiPipelineServiceImpl implements FipiPipelineService {

    @Value("${fipi.task.ege.parser.link}")
    private String fipiParserLink;

    private final WebClient webClient;
    private final TaskRepository taskRepository;

    @Override
    public List<TaskEntity> loadAndSaveFipiTasks(int batchSize) {
        log.info("Отправка запроса в парсер для получения заданий ФИПИ");

        List<TaskDto> taskDtos = webClient.post()
                .uri(fipiParserLink)
                .bodyValue(FipiLoadRequestDto.builder()
                        .subject("rus")
                        .startPage(0)
                        .maxPages(198)
                        .projectUrl("https://ege.fipi.ru/bank/index.php?proj=AF0ED3F2557F8FFC4C06F80B6803FD26")
                        .grade(11L)
                        .build())
                .retrieve()
                .bodyToFlux(TaskDto.class)
                .collectList()
                .block();

        log.info("Получено {} заданий от парсера", taskDtos != null ? taskDtos.size() : 0);

        if (taskDtos == null || taskDtos.isEmpty()) {
            log.warn("Парсер вернул пустой список");
            return List.of();
        }

        List<TaskEntity> entities = taskDtos.stream()
                .map(TaskDtoMapper::toEntity)
                .toList();

        List<String> externalIds = entities.stream()
                .map(TaskEntity::getExternalId)
                .filter(id -> id != null && !id.isBlank())
                .toList();

        List<TaskEntity> existing = taskRepository.findByExternalIdIn(externalIds);
        Set<String> existingIds = existing.stream()
                .map(TaskEntity::getExternalId)
                .collect(Collectors.toSet());

        List<TaskEntity> newTasks = entities.stream()
                .filter(t -> !existingIds.contains(t.getExternalId()))
                .toList();

        log.info("Новых заданий: {}, уже в БД: {}", newTasks.size(), existingIds.size());

        if (!newTasks.isEmpty()) {
            List<TaskEntity> saved = taskRepository.saveAll(newTasks);
            log.info("Сохранено в БД {} заданий", saved.size());
            return saved;
        }

        return List.of();
    }
}