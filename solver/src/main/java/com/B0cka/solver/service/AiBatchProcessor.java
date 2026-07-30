package com.B0cka.solver.service;

import com.B0cka.common.dto.FipiTaskDto;

import java.util.List;

public interface AiBatchProcessor {

    List<List<FipiTaskDto>> distributeTasks(List<FipiTaskDto> tasks);

    int safeLen(String s);

    List<FipiTaskDto> process(List<FipiTaskDto> tasks,
                          AiProcessingStrategy strategy);

}
