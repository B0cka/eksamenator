package com.B0cka.ege.component;

import com.B0cka.ege.repository.SolvedTaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class UserProgressCache {

    private final SolvedTaskRepository solvedTaskRepository;

    private final RedisTemplate<String, Long> redisTemplate;

    private static final long CACHE_TTL_DAYS = 12;

    public Set<Long> getSolvedIds(String userId) {
        String key = getUserKey(userId);

        Boolean hasKey = redisTemplate.hasKey(key);

        if (Boolean.TRUE.equals(hasKey)) {
            Set<Long> members = redisTemplate.opsForSet().members(key);
            return members != null ? members : Collections.emptySet();
        }

        log.info("Miss в кэше для юзера {}, гружу из БД ", userId);
        Set<Long> solvedFromDb = solvedTaskRepository.findTaskIdsByUserId(userId);

        if (!solvedFromDb.isEmpty()) {
            Long[] arr = solvedFromDb.toArray(new Long[0]);
            redisTemplate.opsForSet().add(key, arr);
            redisTemplate.expire(key, CACHE_TTL_DAYS, TimeUnit.DAYS);
        }
        return solvedFromDb;
    }

    public void clearSolved(String userId) {
        log.info("Сбрасываю кэш решённых задач для пользователя {}", userId);
        redisTemplate.delete(getUserKey(userId));
    }

    private String getUserKey(String userId) {
        return "ege:user:" + userId + ":solved";
    }

    public void addSolvedToCache(String userId, List<Long> taskIds){
        log.info("Сохраняю в кеш решенные задачи");
        if (taskIds.isEmpty()) return;
        redisTemplate.opsForSet().add(getUserKey(userId), taskIds.toArray(new Long[0]));
        redisTemplate.expire(getUserKey(userId), CACHE_TTL_DAYS, TimeUnit.DAYS);
    }

}