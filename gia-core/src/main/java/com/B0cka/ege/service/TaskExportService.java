package com.B0cka.ege.service;

import com.B0cka.ege.entity.TaskEntity;

import java.util.List;

public interface TaskExportService {

    List<TaskEntity> exportSolvedTasks(int batchSize, String subject, Long grade, String source);


}
