package com.B0cka.ege.service.impl;

import com.B0cka.ege.entity.SolvedTaskEntity;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.SolvedTaskRepository;
import com.B0cka.ege.repository.TaskRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class TaskHistoryService {

    private final TaskRepository taskRepository;
    private final SolvedTaskRepository solvedTaskRepository;

    @Async
    public void saveIssuedTasksAsync(String userId, List<Long> taskIds, Long grade, String subject) {
        try {
            log.debug("Async сохранение {} выданных задач для userId={}, grade={}, subject={}",
                    taskIds.size(), userId, grade, subject);

            List<TaskEntity> tasks = taskRepository.findAllById(taskIds);

            List<SolvedTaskEntity> entities = tasks.stream()
                    .map(task -> SolvedTaskEntity.builder()
                            .userId(userId)
                            .taskId(task.getId())
                            .externalId(task.getExternalId())
                            .myself(false)      // выданные, не решённые
                            .correct(null)      // ещё не проверено
                            .answeredAt(LocalDateTime.now())
                            .build())
                    .toList();

            solvedTaskRepository.saveAll(entities);

            log.debug("Async сохранено {} выданных задач для userId={}", entities.size(), userId);
        } catch (Exception e) {
            log.error("Ошибка async сохранения истории для userId={}, grade={}, subject={}: {}",
                    userId, grade, subject, e.getMessage(), e);
        }
    }
}