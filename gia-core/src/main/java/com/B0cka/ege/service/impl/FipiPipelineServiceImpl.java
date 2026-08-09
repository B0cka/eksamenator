package com.B0cka.ege.service.impl;

import com.B0cka.common.dto.FipiAnswerType;
import com.B0cka.common.dto.FipiLoadRequestDto;
import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.ege.component.mapper.TaskDtoMapper;
import com.B0cka.ege.config.FipiProjectsProperties;
import com.B0cka.ege.dto.response.TaskTypeStats;
import com.B0cka.ege.repository.TaskStatsProjection;
import com.B0cka.ege.dto.response.TasksStats;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.repository.TaskTypeStatsProjection;
import com.B0cka.ege.service.FipiPipelineService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class FipiPipelineServiceImpl implements FipiPipelineService {

    @Value("${fipi.task.ege.parser.link}")
    private String fipiParserLink;

    @Value("${fipi.task.ege.classifier.link}")
    private String fipiClassifierLink;

    @Value("${fipi.task.ege.solver.link:http://localhost:9999/api/solver/solve/batch}")
    private String fipiSolverLink;

    private final FipiProjectsProperties fipiProperties;
    private final WebClient webClient;
    private final TaskRepository taskRepository;

    @Override
    public List<TaskEntity> loadAndSaveFipiTasks(int batchSize, String subject) {
        FipiProjectsProperties.ProjectConfig config = fipiProperties.getProjects().get(subject);

        if (config == null) {
            log.error("Конфиг для предмета '{}' не найден в fipi.projects", subject);
            return List.of();
        }

        log.info("Загрузка заданий ФИПИ: subject={}, projectUrl={}", subject, config.getProjectUrl());

        List<FipiTaskDto> taskDtos = webClient.post()
                .uri(config.getParserLink())
                .bodyValue(FipiLoadRequestDto.builder()
                        .subject(subject)
                        .startPage(0)
                        .maxPages(batchSize)
                        .projectUrl(config.getProjectUrl())
                        .grade(11L)
                        .build())
                .retrieve()
                .bodyToFlux(FipiTaskDto.class)
                .collectList()
                .block();

        log.info("Получено {} заданий от парсера", taskDtos != null ? taskDtos.size() : 0);
        log.info("полученные задания: {}", taskDtos);

        if (taskDtos == null || taskDtos.isEmpty()) {
            log.warn("Парсер вернул пустой список");
            return List.of();
        }
        
        List<TaskEntity> entities = taskDtos.stream()
                .map(TaskDtoMapper::fromFipi)
                .toList();



        log.info("полученные задания после маппера: {}", entities);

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
            log.info("Сохраняемые задания: {}", newTasks);
            List<TaskEntity> saved = taskRepository.saveAll(newTasks);
            log.info("Сохранено в БД {} заданий", saved.size());
            return saved;
        }

        return List.of();
    }

    @Override
    public List<TaskEntity> classifierAndSaveFipiTasks(int batchSize, String subject) {
        log.info("Поиск задач для классификации (taskType = 'FIPI')");

        List<TaskEntity> pendingTasks = taskRepository.findByTaskTypeAndSubject("FIPI", subject, PageRequest.of(0, batchSize));
        if (pendingTasks.isEmpty()) {
            log.warn("Нет задач для классификации");
            return List.of();
        }

        // 🔥 1. Маппим Entity в DTO, чтобы не было LazyInitializationException
        List<FipiTaskDto> dtosToSend = pendingTasks.stream()
                .map(TaskDtoMapper::toFipi)
                .toList();

        log.info("Отправка {} задач в солвер для классификации", dtosToSend.size());

        // 🔥 2. Солвер ожидает и возвращает FipiTaskDto!
        List<FipiTaskDto> classified = webClient.post()
                .uri(fipiClassifierLink)
                .bodyValue(dtosToSend)
                .retrieve()
                .bodyToFlux(FipiTaskDto.class)
                .collectList()
                .block();

        if (classified == null || classified.isEmpty()) {
            log.error("Солвер вернул пустой список");
            return List.of();
        }

        Map<String, FipiTaskDto> classifiedMap = classified.stream()
                .filter(dto -> dto.getExternalId() != null)
                .collect(Collectors.toMap(FipiTaskDto::getExternalId, dto -> dto));

        int successCount = 0;
        int failCount = 0;

        for (TaskEntity entity : pendingTasks) {
            FipiTaskDto dto = classifiedMap.get(entity.getExternalId());

            if (dto != null && dto.getTaskType() != null
                    && !dto.getTaskType().equals("FIPI")
                    && !dto.getTaskType().isBlank()) {

                entity.setTaskType(dto.getTaskType());
                successCount++;
                log.debug("{} → тип {}", entity.getExternalId(), dto.getTaskType());
            } else {
                entity.setTaskType("FIPI");
                failCount++;
                log.warn("{} не классифицирована", entity.getExternalId());
            }
        }

        List<TaskEntity> saved = taskRepository.saveAll(pendingTasks);
        log.info("Обновлено {} задач: {} успешно, {} неудачно", saved.size(), successCount, failCount);
        return saved;
    }

    @Override
    public List<TaskEntity> solveAndSaveFipiTasks(int batchSize, String type) {
        log.info("🔍 Поиск задач типа '{}' для решения (без ответа)", type);

        List<TaskEntity> pendingTasks = taskRepository.findByTaskTypeAndAnswerIsNull(
                type,
                org.springframework.data.domain.PageRequest.of(0, batchSize)
        );

        if (pendingTasks.isEmpty()) {
            log.warn("Нет задач типа '{}' для решения", type);
            return List.of();
        }

        List<TaskEntity> solvableTasks = pendingTasks.stream()
                .filter(t -> t.getAnswerType() != FipiAnswerType.UNKNOWN
                        && t.getAnswerType() != FipiAnswerType.OPEN_ANSWER)
                .toList();

        int skippedCount = pendingTasks.size() - solvableTasks.size();
        if (skippedCount > 0) {
            log.info("⏭️ Отфильтровано {} задач (UNKNOWN/OPEN_ANSWER), их решать не будем", skippedCount);
        }

        if (solvableTasks.isEmpty()) {
            log.warn("Все найденные задачи типа '{}' — вторая часть, в солвер отправлять нечего", type);
            return List.of();
        }

        // 🔥 Маппим в DTO перед отправкой (избегаем LazyInitializationException)
        List<FipiTaskDto> dtosToSend = solvableTasks.stream()
                .map(TaskDtoMapper::toFipi)
                .toList();

        log.info("Отправка {} задач в солвер", dtosToSend.size());

        // 🔥 Solver принимает и возвращает FipiTaskDto
        List<FipiTaskDto> solvedDtos = webClient.post()
                .uri(fipiSolverLink)
                .bodyValue(dtosToSend)
                .retrieve()
                .bodyToFlux(FipiTaskDto.class)
                .collectList()
                .block();

        if (solvedDtos == null || solvedDtos.isEmpty()) {
            log.error("Солвер вернул пустой список");
            return List.of();
        }

        Map<String, FipiTaskDto> solvedMap = solvedDtos.stream()
                .filter(dto -> dto.getExternalId() != null)
                .collect(Collectors.toMap(FipiTaskDto::getExternalId, dto -> dto, (a, b) -> a));

        int successCount = 0;
        int failCount = 0;

        for (TaskEntity entity : solvableTasks) {
            FipiTaskDto solvedDto = solvedMap.get(entity.getExternalId());
            if (solvedDto != null
                    && solvedDto.getAnswer() != null
                    && !solvedDto.getAnswer().isBlank()) {
                entity.setAnswer(solvedDto.getAnswer());
                entity.setSolutionHtml(solvedDto.getSolutionHtml());
                successCount++;
                log.debug("{} → ответ: {}",
                        entity.getExternalId(),
                        truncate(solvedDto.getAnswer(), 50));
            } else {
                failCount++;
                log.warn("{} не решена", entity.getExternalId());
            }
        }

        taskRepository.saveAll(solvableTasks);
        log.info("Обновлено {} задач: {} успешно, {} неудачно",
                solvableTasks.size(), successCount, failCount);

        return solvableTasks;
    }

    @Override
    public List<TasksStats> statsOfTask(String source, String subject, Long grade) {
        List<TaskStatsProjection> projections = taskRepository.getStatsGroupedByType(source, subject, grade);

        return projections.stream()
                .map(p -> TasksStats.builder()
                        .type(p.getType())
                        .solved(p.getSolved())
                        .notSolved(p.getNotSolved())
                        .sumCount(p.getSumCount())
                        .source(source != null ? source : "ALL")
                        .subject(subject != null ? subject : "ALL")
                        .grade(grade != null ? grade : 0L)
                        .build())
                .toList();
    }

    @Override
    public List<TaskTypeStats> getTaskTypeStats(String subject, Long grade) {
        log.info("📊 Получение статистики по типам (subject={}, grade={})", subject, grade);
        List<TaskTypeStatsProjection> projections = taskRepository.getTaskTypeStats(subject, grade);

        List<TaskTypeStats> result = projections.stream()
                .map(p -> TaskTypeStats.builder()
                        .type(p.getType())
                        .totalCount(p.getTotalCount())
                        .solvedCount(p.getSolvedCount())
                        .unsolvedCount(p.getUnsolvedCount())
                        .build())
                .toList();

        log.info("📊 Найдено {} типов задач", result.size());
        return result;
    }

    @Override
    public Map<String, Integer> solveAllUnsolvedTasks(int batchSize, String subject, Long grade) {
        log.info("🚀 Массовое решение: batchSize={}, subject={}, grade={}", batchSize, subject, grade);

        List<TaskTypeStats> stats = getTaskTypeStats(subject, grade);
        Map<String, Integer> results = new HashMap<>();
        int grandTotal = 0;

        for (TaskTypeStats stat : stats) {
            if (stat.getUnsolvedCount() == null || stat.getUnsolvedCount() == 0) {
                log.info("⏭️  Тип {}: всё решено, пропускаем", stat.getType());
                continue;
            }

            log.info("📝 Тип {}: {} нерешённых из {}",
                    stat.getType(), stat.getUnsolvedCount(), stat.getTotalCount());

            int processedForType = 0;
            int emptyBatchesInRow = 0;

            while (true) {
                try {
                    List<TaskEntity> solved = solveAndSaveFipiTasks(batchSize, stat.getType());

                    if (solved.isEmpty()) {
                        emptyBatchesInRow++;
                        if (emptyBatchesInRow >= 3) {
                            log.warn("⚠️ Тип {}: 3 пустых батча подряд, останавливаюсь", stat.getType());
                            break;
                        }
                        continue;
                    }

                    emptyBatchesInRow = 0;
                    processedForType += solved.size();
                    grandTotal += solved.size();

                    log.info("✅ Тип {}: +{} решено (итого по типу: {}, глобально: {})",
                            stat.getType(), solved.size(), processedForType, grandTotal);

                } catch (Exception e) {
                    log.error("💥 Тип {}: ошибка при решении: {}", stat.getType(), e.getMessage(), e);
                    break;
                }
            }

            results.put(stat.getType(), processedForType);
        }

        log.info("🎉 Массовое решение завершено! Всего решено: {} задач", grandTotal);
        return results;
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "null";
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "...";
    }
}