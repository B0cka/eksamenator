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
        Set<Long> ids = redisTemplate.opsForSet().members(KEY_PREFIX + type);
        return ids != null ? ids : Collections.emptySet();
    }

}
