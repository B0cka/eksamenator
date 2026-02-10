package com.B0cka.ege.service;

import com.B0cka.ege.dto.TaskDto;

import java.util.List;

public interface TaskService {

    List<TaskDto> generateUniqueVariant(String userId, String type, int count);

    TaskDto getTaskById(String taskId);
}
