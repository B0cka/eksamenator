package com.B0cka.solver.controller;

import com.B0cka.common.dto.FipiTaskDto;
import com.B0cka.solver.service.TaskClassifier;
import com.B0cka.solver.service.TaskSolver;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/solver")
@RequiredArgsConstructor
public class TaskSolverController {

    private final TaskSolver taskSolver;
    private final TaskClassifier taskClassifier;

    @PostMapping("/solve/batch")
    public List<FipiTaskDto> solveBatch(@RequestBody List<FipiTaskDto> tasks) {
        return taskSolver.solveBatch(tasks);
    }

    @PostMapping("/classifier")
    public List<FipiTaskDto> classifierBath(@RequestBody List<FipiTaskDto> tasks){
        return taskClassifier.classifier(tasks);
    }

    @PostMapping("/transcribe")
    public List<FipiTaskDto> transcribeTasks(@RequestBody List<FipiTaskDto> tasks)
    {
        return taskSolver.transcribeTasks(tasks);
    }

}