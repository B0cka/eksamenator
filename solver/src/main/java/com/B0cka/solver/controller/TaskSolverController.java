package com.B0cka.solver.controller;

import com.B0cka.solver.dto.TaskDto;
import com.B0cka.solver.service.TaskSolver;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/solver")
@RequiredArgsConstructor
public class TaskSolverController {

    private final TaskSolver taskSolver;

    @PostMapping("/solve/batch")
    public List<TaskDto> solveBatch(@RequestBody List<TaskDto> tasks) {
        return taskSolver.solveBatch(tasks);
    }
}