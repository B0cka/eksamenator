package com.B0cka.ege.component;

import com.B0cka.ege.repository.SolvedTaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
@RequiredArgsConstructor
@Slf4j
public class UserProgressCache {

    private final SolvedTaskRepository solvedTaskRepository;

    private final Map<String, Set<Long>> cache = new ConcurrentHashMap<>();

    public Set<Long> getSolvedIds(String userId) {
        return cache.computeIfAbsent(userId, id -> {
            log.info("Подгружаю историю из БД для юзера: {}", id);
            return solvedTaskRepository.findTaskIdsByUserId(id);
        });
    }


    public void addSolvedToCache(String userId, List<Long> taskIds) {
        Set<Long> solved = getSolvedIds(userId);

        solved.addAll(taskIds);
    }
}