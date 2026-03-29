package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.TaskIdCache;
import com.B0cka.ege.component.UserProgressCache;
import com.B0cka.ege.component.mapper.TaskDtoMapper;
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
    private final UserProgressCache userCache;
    private final UserRepository userRepository;
    private final TaskIdCache taskIdCache;

    @Override
    public List<TaskDto> generateUniqueVariantByGradeAndTypeAndSubject(Long grade, String type, int count, String subject) {
        String userId = getCurrentUserId();

        if (userRepository.findByExternalId(userId).isEmpty()) {
            throw new NotFoundException("Юзера с id " + userId + " не существует!");
        }

       Set<Long> allIds = taskIdCache.getIdsByTypeAndGradeAndSubject(type, grade, subject);


        if (allIds.isEmpty()) {
            List<Long> taskIdCacheLong =  taskRepository.findIdsByGradeAndTaskTypeAndSubject(grade, type, subject);
            if(taskIdCacheLong.isEmpty()) {
                return Collections.emptyList();
            }
            allIds = Set.copyOf(taskIdCacheLong);
        }

        Set<Long> solvedIds = userCache.getSolvedIds(userId ,grade);

        List<Long> availableIds = new ArrayList<>(allIds);
        availableIds.removeAll(solvedIds);

        if (availableIds.isEmpty()) {
            userCache.clearSolved(userId, grade);
            availableIds = new ArrayList<>(allIds);

        }

        Collections.shuffle(availableIds);

        int limit = Math.min(count, availableIds.size());
        List<Long> selectedIds = new ArrayList<>(availableIds.subList(0, limit));

        userCache.addSolvedToCache(userId, selectedIds, grade);
        saveHistoryAsync(userId, selectedIds);

        List<TaskEntity> tasks = taskRepository.findAllById(selectedIds);

        return tasks.stream()
                .map(TaskDtoMapper::fromEntity)
                .collect(Collectors.toList());
    }

    @Override
    public List<TaskDto> pickTasksForVariant(Long grade, String type, int count, String subject) {

        String userId = getCurrentUserId();

        if (userRepository.findByExternalId(userId).isEmpty()) {
            throw new NotFoundException("Юзера с id " + userId + " не существует!");
        }

        Set<Long> allIds = taskIdCache.getIdsByTypeAndGradeAndSubject(type, grade, subject);

        if (allIds.isEmpty()) {
            List<Long> taskIdCacheLong = taskRepository.findIdsByGradeAndTaskTypeAndSubject(grade, type, subject);
            if (taskIdCacheLong.isEmpty()) {
                return Collections.emptyList();
            }
            allIds = Set.copyOf(taskIdCacheLong);
        }

        List<Long> availableIds = new ArrayList<>(allIds);
        Collections.shuffle(availableIds);

        int limit = Math.min(count, availableIds.size());
        List<Long> selectedIds = new ArrayList<>(availableIds.subList(0, limit));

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
            log.error("Ошибка при сохранении истории для юзера {}: {}", userId, e.getMessage(), e);
        }
    }

    @Override
    public TaskDto getTaskByExternalIdAndGradeAndSubject(String taskId, Long grade, String subject) {
        TaskEntity task = taskRepository.findByExternalIdAndGradeAndSubject(taskId, grade, subject)
                .orElseThrow(() -> new NotFoundException("Такого задания нет"));

        return TaskDtoMapper.fromEntity(task);
    }

    private String getCurrentUserId() {
        return (String) SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getPrincipal();
    }
}