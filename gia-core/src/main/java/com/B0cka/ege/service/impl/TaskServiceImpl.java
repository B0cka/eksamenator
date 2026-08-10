package com.B0cka.ege.service.impl;

import com.B0cka.ege.aspect.TrackEvent;
import com.B0cka.ege.component.cache.TaskIdCache;
import com.B0cka.ege.component.cache.UserProgressCache;
import com.B0cka.ege.component.mapper.TaskDtoMapper;
import com.B0cka.ege.dto.response.TaskDto;
import com.B0cka.ege.entity.SolvedTaskEntity;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.enums.AppEventType;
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
    private final UserProgressCache userCache;
    private final UserRepository userRepository;
    private final TaskIdCache taskIdCache;
    private final TaskHistoryService taskHistoryService;

    @TrackEvent(
            value = AppEventType.TASK_BATCH_REQUEST,
            gradeParam = "grade",
            subjectParam = "subject"
    )
    @Override
    public List<TaskDto> generateUniqueVariantByGradeAndTypeAndSubject(
            Long grade, String type, int count, String subject, String source) {

        String userId = getCurrentUserId();
        if (userRepository.findByExternalId(userId).isEmpty()) {
            throw new NotFoundException("Юзера с id " + userId + " не существует!");
        }

        // 1. Берём ВСЕ id из кэша (без фильтрации по source)
        Set<Long> allIds = taskIdCache.getIdsByTypeAndGradeAndSubject(type, grade, subject);
        if (allIds.isEmpty()) {
            List<Long> fromDb = taskRepository.findIdsByGradeAndTaskTypeAndSubject(grade, type, subject);
            if (fromDb.isEmpty()) return Collections.emptyList();
            allIds = Set.copyOf(fromDb);
        }

        // 2. Грузим сущности одним запросом
        List<TaskEntity> allTasks = taskRepository.findAllById(allIds);

        // 3. Фильтруем по source, если задан
        List<TaskEntity> filtered;
        boolean usedFallback = false;

        if (source != null && !source.isBlank()) {
            filtered = allTasks.stream()
                    .filter(t -> source.equalsIgnoreCase(t.getSource()))
                    .toList();

            // 4. FALLBACK: если в source нет задач (или меньше count) — берём все
            if (filtered.size() < count) {
                log.warn("⚠️ Source='{}' has only {} tasks for grade={} type={} subject={}, " +
                                "fallback to ALL sources ({} available)",
                        source, filtered.size(), grade, type, subject, allTasks.size());
                filtered = allTasks;
                usedFallback = true;
            }
        } else {
            filtered = allTasks;
        }

        // 5. Вычитаем уже решённые (кэш общий, без учёта source)
        Set<Long> solvedIds = userCache.getSolvedIds(userId, grade, subject);
        List<TaskEntity> available = filtered.stream()
                .filter(t -> !solvedIds.contains(t.getId()))
                .toList();

        // 6. Если все решены — сбрасываем и берём заново (из отфильтрованного набора!)
        if (available.isEmpty()) {
            userCache.clearSolved(userId, grade, subject);
            available = filtered;
        }

        // 7. shuffle + limit
        List<TaskEntity> shuffled = new ArrayList<>(available);
        Collections.shuffle(shuffled);
        int limit = Math.min(count, shuffled.size());
        List<TaskEntity> selected = shuffled.subList(0, limit);

        // 8. Сохраняем в кэш выданных (source не важен — ID уникальны)
        List<Long> selectedIds = selected.stream().map(TaskEntity::getId).toList();
        userCache.addSolvedToCache(userId, selectedIds, grade, subject);
        taskHistoryService.saveIssuedTasksAsync(userId, selectedIds, grade, subject);

        if (usedFallback) {
            log.info("📦 Fallback сработал: выдано {} задач из всех источников " +
                    "(вместо source={})", selected.size(), source);
        }

        return selected.stream()
                .map(TaskDtoMapper::fromEntity)
                .collect(Collectors.toList());
    }
    @Override
    public List<TaskDto> pickTasksForVariant(
            Long grade, String type, int count, String subject, String source) {

        String userId = getCurrentUserId();
        if (userRepository.findByExternalId(userId).isEmpty()) {
            throw new NotFoundException("Юзера с id " + userId + " не существует!");
        }

        Set<Long> allIds = taskIdCache.getIdsByTypeAndGradeAndSubject(type, grade, subject);
        if (allIds.isEmpty()) {
            List<Long> fromDb = taskRepository.findIdsByGradeAndTaskTypeAndSubject(grade, type, subject);
            if (fromDb.isEmpty()) return Collections.emptyList();
            allIds = Set.copyOf(fromDb);
        }

        List<TaskEntity> allTasks = taskRepository.findAllById(allIds);

        // Фильтрация по source + fallback
        List<TaskEntity> filtered;
        if (source != null && !source.isBlank()) {
            filtered = allTasks.stream()
                    .filter(t -> source.equalsIgnoreCase(t.getSource()))
                    .toList();
            if (filtered.size() < count) {
                log.warn("⚠️ Source='{}' fallback in pickTasksForVariant", source);
                filtered = allTasks;
            }
        } else {
            filtered = allTasks;
        }

        List<TaskEntity> shuffled = new ArrayList<>(filtered);
        Collections.shuffle(shuffled);
        int limit = Math.min(count, shuffled.size());
        List<TaskEntity> selected = shuffled.subList(0, limit);

        return selected.stream()
                .map(TaskDtoMapper::fromEntity)
                .collect(Collectors.toList());
    }


    @TrackEvent(
            value = AppEventType.TASK_VIEW,
            gradeParam = "grade",
            subjectParam = "subject"
    )
    @Override
    public TaskDto getTaskByExternalIdAndGradeAndSubject(String taskId, Long grade, String subject, String source) {
        TaskEntity task = taskRepository.findByExternalIdAndGradeAndSubjectAndSource(taskId, grade, subject, source)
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