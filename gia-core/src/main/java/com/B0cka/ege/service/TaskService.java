package com.B0cka.ege.service;

import com.B0cka.ege.dto.response.TaskDto;
import com.B0cka.ege.service.flow.FlowNextResult;

import java.util.List;

public interface TaskService {
    FlowNextResult nextFlowTask(Long grade, String subject, String source);
    List<TaskDto> generateUniqueVariantByGradeAndTypeAndSubject(Long grade, String type, int count, String subject, String source);
    TaskDto getTaskByExternalIdAndGradeAndSubject(String taskId, Long grade, String subject, String source);
    List<TaskDto> pickTasksForVariant(Long grade, String type, int count, String subject, String source);
}