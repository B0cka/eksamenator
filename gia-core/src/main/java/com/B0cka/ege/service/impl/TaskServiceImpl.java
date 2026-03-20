package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.TaskDtoMapper;
import com.B0cka.ege.component.TaskIdCache;
import com.B0cka.ege.component.UserProgressCache;
import com.B0cka.ege.dto.TaskDto;
import com.B0cka.ege.entity.SolvedTaskEntity;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.ex.NotFoundException;
import com.B0cka.ege.repository.SolvedTaskRepository;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.repository.UserRepository;
import com.B0cka.ege.service.TaskService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class TaskServiceImpl implements TaskService {

    private final TaskRepository taskRepository;
    private final SolvedTaskRepository solvedTaskRepository;
    private final TaskIdCache taskIdCache;
    private final UserProgressCache userCache;
    private final UserRepository userRepository;


    @Override
    public List<TaskDto> generateUniqueVariant(String type, int count) {

        String userId = getCurrentUserId();

        if (userRepository.findByExternalId(userId).isEmpty()) {
            throw new NotFoundException("Юзера с id " + userId + " не существует!");
        }

        Set<Long> allIds = taskIdCache.getIdsByType(type);
        log.info("generateUniqueVariant: type={}, allIds={}", type, allIds.size());

        if (allIds.isEmpty()) {
            log.warn("Для type={} вообще нет задач", type);
            return Collections.emptyList();
        }

        Set<Long> solvedIds = userCache.getSolvedIds(userId);
        log.info("generateUniqueVariant: userId={}, solvedIds={}", userId, solvedIds.size());

        List<Long> availableIds = new ArrayList<>(allIds);
        availableIds.removeAll(solvedIds);

        log.info("generateUniqueVariant: availableIds after removeAll={}", availableIds.size());

        if (availableIds.isEmpty()) {
            log.info("Пользователь {} исчерпал все задачи type={}, начинаю цикл заново", userId, type);

            userCache.clearSolved(userId);
            availableIds = new ArrayList<>(allIds);

            log.info("generateUniqueVariant: availableIds after refill={}", availableIds.size());
        }

        Collections.shuffle(availableIds);

        int limit = Math.min(count, availableIds.size());
        List<Long> selectedIds = new ArrayList<>(availableIds.subList(0, limit));

        log.info("generateUniqueVariant: selectedIds={}", selectedIds.size());

        userCache.addSolvedToCache(userId, selectedIds);
        saveHistoryAsync(userId, selectedIds);

        List<TaskEntity> tasks = taskRepository.findAllById(selectedIds);

        return tasks.stream()
                .map(TaskDtoMapper::fromEntity)
                .collect(Collectors.toList());
    }

    @Async
    public void saveHistoryAsync(String userId, List<Long> taskIds) {

        try {

            List<SolvedTaskEntity> entities = taskIds.stream()
                    .map(taskId -> SolvedTaskEntity.builder()
                            .userId(userId)
                            .taskId(taskId)
                            .build())
                    .toList();

            solvedTaskRepository.saveAll(entities);
        } catch (Exception e) {
            log.error("Ошибка при сохранении истории для юзера {}: {}", userId, e.getMessage());
        }
    }

    @Override
    public TaskDto getTaskById(String taskId) {
        TaskEntity task = taskRepository.findByExternalId(taskId).orElseThrow(() -> new NotFoundException("Такого задания нет"));
        return TaskDtoMapper.fromEntity(task);
    }

    private String getCurrentUserId() {
        return (String) SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getPrincipal();
    }

}