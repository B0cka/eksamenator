package com.B0cka.ege.service;

import com.B0cka.ege.dto.TaskDto;

import java.util.List;

public interface TaskService {

    List<TaskDto> generateUniqueVariantByGrade(Long grade, String type, int count);

    TaskDto getTaskByIdAndGrade(String taskId, Long grade);
}
