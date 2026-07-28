package com.B0cka.ege.component.cache;

import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.TaskRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class TaskExternalIdCache {

    private final TaskRepository taskRepository;
    private final RedisTemplate<String, Long> redisTemplate;

    private static final String KEY_PREFIX = "ege:task:external:";

    @PostConstruct
    @Scheduled(fixedRate = 3600000)
    public void reg() {
        log.info("Обновление кэша externalId -> taskId в Redis...");

        List<TaskRepository.TaskIdExternalIdGradeAndSubject> rows =
                taskRepository.findAllIdsExternalIdsGradesAndSubjects();

        for (TaskRepository.TaskIdExternalIdGradeAndSubject row : rows) {
            if (row.getId() == null || row.getExternalId() == null || row.getGrade() == null || row.getSubject() == null) {
                continue;
            }

            String key = buildKey(row.getGrade(), row.getSubject(), row.getExternalId());
            redisTemplate.opsForValue().set(key, row.getId(), 2, TimeUnit.HOURS);
        }

        log.info("Готово! Кэш externalId -> taskId обновлён, записей: {}", rows.size());
    }

    public Long getTaskId(Long grade, String subject, String externalId) {
        String key = buildKey(grade, subject, externalId);

        Long taskId = redisTemplate.opsForValue().get(key);
        if (taskId != null) {
            log.info("TaskExternalIdCache hit for grade={}, subject={}, externalId={} -> taskId={}",
                    grade, subject, externalId, taskId);
            return taskId;
        }

        log.warn("TaskExternalIdCache miss for grade={}, subject={}, externalId={}, loading from DB",
                grade, subject, externalId);

        TaskEntity task = taskRepository.findByExternalIdAndGradeAndSubject(externalId, grade, subject)
                .orElse(null);

        if (task == null) {
            log.warn("Task not found in DB for grade={}, subject={}, externalId={}",
                    grade, subject, externalId);
            return null;
        }

        redisTemplate.opsForValue().set(key, task.getId(), 2, TimeUnit.HOURS);

        log.info("TaskExternalIdCache restored from DB: grade={}, subject={}, externalId={} -> taskId={}",
                grade, subject, externalId, task.getId());

        return task.getId();
    }

    private String buildKey(Long grade, String subject, String externalId) {
        return KEY_PREFIX + "grade:" + grade + ":subject:" + subject + ":external:" + externalId;
    }
}