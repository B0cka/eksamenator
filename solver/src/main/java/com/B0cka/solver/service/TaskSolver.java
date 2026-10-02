package com.B0cka.solver.service;

import com.B0cka.common.dto.FipiTaskDto;
import java.util.List;

public interface TaskSolver {

    List<FipiTaskDto> solveBatch(List<FipiTaskDto> tasks);
    List<FipiTaskDto> transcribeTasks(List<FipiTaskDto> tasks);

}