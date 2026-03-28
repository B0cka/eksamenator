package com.B0cka.ege.component;

import com.B0cka.ege.repository.TaskRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class TaskIdCache {

    private final TaskRepository taskRepository;
    private final RedisTemplate<String, Long> redisTemplate;

    private static final String KEY_PREFIX = "ege:tasks:grade:";

    @PostConstruct
    @Scheduled(fixedRate = 3600000)
    public void reg() {
        log.info("Обновление кэша задач в Redis...");

        List<TaskRepository.TaskIdTypeAndGrade> rows = taskRepository.findAllIdsAndTypesAndGrades();

        Map<String, List<Long>> grouped = rows.stream()
                .filter(r -> r.getGrade() != null && r.getTaskType() != null)
                .collect(Collectors.groupingBy(
                        r -> buildKey(r.getGrade(), r.getTaskType()),
                        Collectors.mapping(TaskRepository.TaskIdTypeAndGrade::getId, Collectors.toList())
                ));

        grouped.forEach((key, ids) -> {
            redisTemplate.delete(key);

            if (!ids.isEmpty()) {
                redisTemplate.opsForSet().add(key, ids.toArray(new Long[0]));
                redisTemplate.expire(key, 2, TimeUnit.HOURS);
            }
        });

        log.info("Готово! Обновлено {} ключей типов задач в Redis.", grouped.size());
    }

    public Set<Long> getIdsByType(String type, Long grade) {
        String key = buildKey(grade, type);

        Set<Long> ids = redisTemplate.opsForSet().members(key);
        if (ids != null && !ids.isEmpty()) {
            log.info("TaskIdCache hit for grade={} type={}: {} ids", grade, type, ids.size());
            return ids;
        }

        log.warn("TaskIdCache miss for grade={} type={}, loading from DB", grade, type);

        List<Long> fromDb = taskRepository.findIdsByGradeAndTaskType(grade, type);
        if (fromDb == null || fromDb.isEmpty()) {
            log.warn("В БД нет задач для grade={} type={}", grade, type);
            return Collections.emptySet();
        }

        redisTemplate.delete(key);
        redisTemplate.opsForSet().add(key, fromDb.toArray(new Long[0]));
        redisTemplate.expire(key, 2, TimeUnit.HOURS);

        log.info("TaskIdCache restored for grade={} type={} from DB: {} ids", grade, type, fromDb.size());
        return new HashSet<>(fromDb);
    }

    private String buildKey(Long grade, String type) {
        return KEY_PREFIX + grade + ":type:" + type;
    }
}