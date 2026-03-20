package com.B0cka.ege.component;

import com.B0cka.ege.repository.TaskRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class TaskIdCache {
    private final TaskRepository taskRepository;

    private final ConcurrentHashMap<String, List<Long>> cache = new ConcurrentHashMap<>();

    private final RedisTemplate<String, Long> redisTemplate;

    private static final String KEY_PREFIX = "ege:tasks:type:";

    @PostConstruct
    @Scheduled(fixedRate = 3600000)
    public void reg() {
        log.info("Обновление кэша задач в Redis...");

        List<TaskRepository.TaskIdAndType> rows = taskRepository.findAllIdsAndTypes();

        Map<String, List<Long>> grouped = rows.stream()
                .collect(Collectors.groupingBy(
                        TaskRepository.TaskIdAndType::getTaskType,
                        Collectors.mapping(TaskRepository.TaskIdAndType::getId, Collectors.toList())
                ));

        grouped.forEach((type, ids) -> {
            String key = KEY_PREFIX + type;

            redisTemplate.delete(key);

            if (!ids.isEmpty()) {
                redisTemplate.opsForSet().add(key, ids.toArray(new Long[0]));
                redisTemplate.expire(key, 2, TimeUnit.HOURS);
            }
        });

        log.info("Готово! Обновлено {} типов задач в Redis.", grouped.size());
    }

    public Set<Long> getIdsByType(String type) {
        String key = KEY_PREFIX + type;

        Set<Long> ids = redisTemplate.opsForSet().members(key);
        if (ids != null && !ids.isEmpty()) {
            log.info("TaskIdCache hit for type {}: {} ids", type, ids.size());
            return ids;
        }

        log.warn("TaskIdCache miss for type {}, loading from DB", type);

        List<Long> fromDb = taskRepository.findIdsByTaskType(type);
        if (fromDb == null || fromDb.isEmpty()) {
            log.warn("В БД нет задач для type={}", type);
            return Collections.emptySet();
        }

        redisTemplate.delete(key);
        redisTemplate.opsForSet().add(key, fromDb.toArray(new Long[0]));
        redisTemplate.expire(key, 2, TimeUnit.HOURS);

        log.info("TaskIdCache restored for type {} from DB: {} ids", type, fromDb.size());
        return new HashSet<>(fromDb);
    }

}
