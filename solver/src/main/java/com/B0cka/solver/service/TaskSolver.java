package com.B0cka.solver.service;

import com.B0cka.solver.dto.TaskDto;

import java.util.List;

public interface TaskSolver {

    List<TaskDto> solveBatch(List<TaskDto> tasks);


}