package com.B0cka.solver.service;

import com.B0cka.solver.dto.TaskDto;

import java.util.List;

public interface AiBatchProcessor {

    List<List<TaskDto>> distributeTasks(List<TaskDto> tasks);

    int safeLen(String s);

    List<TaskDto> process(List<TaskDto> tasks,
                          AiProcessingStrategy strategy);

}
