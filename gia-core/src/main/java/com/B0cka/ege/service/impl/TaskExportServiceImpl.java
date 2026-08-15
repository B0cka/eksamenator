package com.B0cka.ege.service.impl;

import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.service.TaskExportService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Paths;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class TaskExportServiceImpl implements TaskExportService {

    private final TaskRepository taskRepository;
    private final EntityManager entityManager;

    @Override
    @Transactional(readOnly = true)
    public List<TaskEntity> exportSolvedTasks(int batchSize, String subject, Long grade, String source) {
        log.info("Экспорт решённых заданий: subject={}, grade={}, source={}, batchSize={}",
                subject, grade, source, batchSize);

        Page<TaskEntity> page = taskRepository.findSolvedTasks(
                subject, grade, source,
                PageRequest.of(0, batchSize));

        List<TaskEntity> entities = page.getContent();

        log.info("Найдено {} решённых заданий", entities.size());

        entities.forEach(entity -> {
            entityManager.detach(entity);
            entity.setId(null);
            entity.getImages().forEach(i -> i.setUrl(Paths.get(i.getUrl()).getFileName().toString()));
        });

        return entities;

    }
}
