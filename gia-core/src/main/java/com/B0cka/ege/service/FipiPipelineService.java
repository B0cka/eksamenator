package com.B0cka.ege.service;

import com.B0cka.ege.dto.response.TaskTypeStats;
import com.B0cka.ege.dto.response.TasksStats;
import com.B0cka.ege.entity.TaskEntity;

import java.util.List;
import java.util.Map;


public interface FipiPipelineService {

    List<TaskEntity> loadAndSaveFipiTasks(int batchSize, String subject);

    List<TaskEntity> classifierAndSaveFipiTasks(int batchSize, String subject);

    List<TaskEntity> solveAndSaveFipiTasks(int batchSize, String type);

    List<TasksStats> statsOfTask(String source, String subject, Long grade);

    List<TaskTypeStats> getTaskTypeStats(String subject, Long grade);

    Map<String, Integer> solveAllUnsolvedTasks(int batchSize, String subject, Long grade);

}
