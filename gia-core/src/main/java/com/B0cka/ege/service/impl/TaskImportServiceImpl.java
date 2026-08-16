package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.cache.TaskIdCache;
import com.B0cka.ege.component.normalizer.QuestionsNormalizer;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.service.TaskImportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class TaskImportServiceImpl implements TaskImportService {

    private final TaskRepository taskRepository;
    private final QuestionsNormalizer questionsNormalizer;
    private final TaskIdCache cache;

    @Override
    public int importTasksFromJson(List<TaskEntity> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            log.warn("Пустой список задач для импорта");
            return 0;
        }

        List<TaskEntity> tasksToImport = tasks.stream()
                .peek(t -> t.setId(null))
                .peek(t -> {
                    if (t.getImages() != null) {
                        for (var img : t.getImages()) {
                            img.setId(null);
                            img.setTask(t);
                        }
                    }
                })
                .peek(t -> t.setQuestions(
                        questionsNormalizer.normalize(t.getQuestions(), t.getTaskType(), t.getSubject())
                ))
                .collect(Collectors.toList());

        if (tasksToImport.isEmpty()) {
            log.warn("Нет задач для импорта");
            return 0;
        }

        taskRepository.saveAll(tasksToImport);
        log.info("✅ Импортировано {} задач (с нормализацией questions)", tasksToImport.size());
        cache.reg();
        return tasksToImport.size();
    }
}