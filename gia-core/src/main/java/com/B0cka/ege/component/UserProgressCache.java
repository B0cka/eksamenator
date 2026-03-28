package com.B0cka.ege.component;

import com.B0cka.ege.repository.SolvedTaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class UserProgressCache {

    private final SolvedTaskRepository solvedTaskRepository;
    private final RedisTemplate<String, Long> redisTemplate;

    private static final long CACHE_TTL_DAYS = 12;

    public Set<Long> getSolvedIds(String userId, Long grade) {
        String key = getUserKey(userId, grade);

        Boolean hasKey = redisTemplate.hasKey(key);

        if (Boolean.TRUE.equals(hasKey)) {
            Set<Long> members = redisTemplate.opsForSet().members(key);
            return members != null ? members : Collections.emptySet();
        }

        log.info("Miss в кэше для юзера {}, grade={}, гружу из БД", userId, grade);

        Set<Long> solvedFromDb = solvedTaskRepository.findTaskIdsByUserIdAndGrade(userId, grade);

        if (!solvedFromDb.isEmpty()) {
            Long[] arr = solvedFromDb.toArray(new Long[0]);
            redisTemplate.opsForSet().add(key, arr);
            redisTemplate.expire(key, CACHE_TTL_DAYS, TimeUnit.DAYS);
        }

        return solvedFromDb;
    }

    public void clearSolved(String userId, Long grade) {
        log.info("Сбрасываю кэш решённых задач для пользователя {}, grade={}", userId, grade);
        redisTemplate.delete(getUserKey(userId, grade));
    }

    private String getUserKey(String userId, Long grade) {
        return "ege:user:" + userId + ":grade:" + grade + ":solved";
    }

    public void addSolvedToCache(String userId, List<Long> taskIds, Long grade) {
        log.info("Сохраняю в кеш решенные задачи userId={}, grade={}", userId, grade);
        if (taskIds.isEmpty()) return;

        redisTemplate.opsForSet().add(getUserKey(userId, grade), taskIds.toArray(new Long[0]));
        redisTemplate.expire(getUserKey(userId, grade), CACHE_TTL_DAYS, TimeUnit.DAYS);
    }
}