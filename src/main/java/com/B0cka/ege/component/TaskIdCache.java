package com.B0cka.ege.component;

import com.B0cka.ege.repository.TaskRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class TaskIdCache {
    private final TaskRepository taskRepository;

    private final ConcurrentHashMap<String, List<Long>> cache = new ConcurrentHashMap<>();

    @PostConstruct
    @Scheduled(fixedRate = 3600000)
    public void reg(){
        log.info("Обновление таблицы");

        List<TaskRepository.TaskIdAndType> rows = taskRepository.findAllIdsAndTypes();

        Map<String, List<Long>> grouped = rows.stream()
                .collect(Collectors.groupingBy(

                        TaskRepository.TaskIdAndType::getTaskType,

                        Collectors.mapping(TaskRepository.TaskIdAndType::getId, Collectors.toList())
                ));

        cache.clear();
        cache.putAll(grouped);
        List<Long> allIds = rows.stream().map(TaskRepository.TaskIdAndType::getId).toList();
        cache.put("ALL", allIds);

        log.info("Готово! Загружено {} типов.", cache.size());
    }

    public List<Long> getIdsByType(String type) {
        return cache.getOrDefault(type, Collections.emptyList());
    }

}
