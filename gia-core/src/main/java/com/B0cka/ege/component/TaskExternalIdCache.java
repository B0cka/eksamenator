package com.B0cka.ege.component;

import com.B0cka.ege.repository.TaskRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class TaskExternalIdCache {

    private final TaskRepository taskRepository;
    private final RedisTemplate<String, String> redisTemplate;

    private static final String KEY = "ege:tasks:externalIds";

    @PostConstruct
    @Scheduled(fixedRate = 3600000)
    public void refresh() {
        log.info("Обновление кэша externalId...");

        List<String> externalIds = taskRepository.findAllExternalIds();

        redisTemplate.delete(KEY);

        if (!externalIds.isEmpty()) {
            redisTemplate.opsForSet().add(KEY, externalIds.toArray(new String[0]));
        }

        log.info("Кэш externalId обновлён, {} записей", externalIds.size());
    }

    public boolean exists(String externalId) {
        Boolean result = redisTemplate.opsForSet().isMember(KEY, externalId);
        return Boolean.TRUE.equals(result);
    }
}
