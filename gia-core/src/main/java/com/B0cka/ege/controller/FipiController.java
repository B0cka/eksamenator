package com.B0cka.ege.controller;

import com.B0cka.ege.dto.response.TasksStats;
import com.B0cka.ege.service.FipiPipelineService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.concurrent.CompletableFuture;


@RestController
@RequiredArgsConstructor
@RequestMapping("/api/pipeline")
public class FipiController {

    private final FipiPipelineService fipiPipelineService;

    @PostMapping("/load-all")
    public ResponseEntity<String> runLoader(@RequestParam(defaultValue = "10") int batchSize, @RequestParam String subject) {
        CompletableFuture.runAsync(() ->
                fipiPipelineService.loadAndSaveFipiTasks(batchSize, subject)
        );
        return ResponseEntity.ok("Loader started in background. Check logs for progress.");
    }

    @PostMapping("/classify-all")
    public ResponseEntity<String> runClassification(@RequestParam(defaultValue = "50") int batchSize, @RequestParam String subject) {
        CompletableFuture.runAsync(() ->
                fipiPipelineService.classifierAndSaveFipiTasks(batchSize, subject)
        );
        return ResponseEntity.ok("Classification started in background. Check logs for progress.");
    }

    @PostMapping("/solve-type")
    public ResponseEntity<String> runSolver(@RequestParam(defaultValue = "50") int batchSize, String type) {
        CompletableFuture.runAsync(() ->
                fipiPipelineService.solveAndSaveFipiTasks(batchSize, type)
        );
        return ResponseEntity.ok("Solver started in background. Check logs for progress.");
    }

    @GetMapping("/stats-of-tasks")
    public List<TasksStats> statsOfTask(@RequestParam String source, @RequestParam String subject, @RequestParam Long grade){
        return fipiPipelineService.statsOfTask(source, subject, grade);
    }

}
