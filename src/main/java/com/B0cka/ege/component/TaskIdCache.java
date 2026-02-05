package com.B0cka.ege.component;

import com.B0cka.ege.repository.TaskRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import static java.util.Arrays.stream;

@Component
@RequiredArgsConstructor
@Slf4j
public class TaskIdCache {
    private final TaskRepository taskRepository;

    private ConcurrentHashMap<String, List<Long>> cache = new ConcurrentHashMap<>();

    @PostConstruct
    @Scheduled(fixedRate = 3600000)
    public void reg(){
        log.info("Обновление таблицы");

        List<String> ID = taskRepository.getAllExternalId();

        stream() ->Collections.copy();
    }

}
