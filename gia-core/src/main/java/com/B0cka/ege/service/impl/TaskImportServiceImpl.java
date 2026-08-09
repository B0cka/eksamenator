package com.B0cka.ege.service.impl;

import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.service.TaskImportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional
public class TaskImportServiceImpl implements TaskImportService {

    private final TaskRepository taskRepository;

    public int importTasksFromJson(List<TaskEntity> tasks) {
        log.info("Импорт {} заданий из JSON", tasks.size());

        List<TaskEntity> tasksToImport = tasks.stream()
                .filter(t -> t.getAnswer() != null && t.getSolutionHtml() != null)
                .peek(t -> t.setId(null))
                .collect(Collectors.toList());

        if (tasksToImport.isEmpty()) {
            log.warn("Нет задач для импорта (все без ответов)");
            return 0;
        }

        List<TaskEntity> saved = taskRepository.saveAll(tasksToImport);
        log.info("Сохранено {} заданий", saved.size());
        return saved.size();
    }
}
