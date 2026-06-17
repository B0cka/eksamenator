package com.B0cka.ege.service;

import com.B0cka.ege.entity.TaskEntity;

import java.util.List;


public interface FipiPipelineService {

    List<TaskEntity> loadAndSaveFipiTasks(int batchSize);

}
