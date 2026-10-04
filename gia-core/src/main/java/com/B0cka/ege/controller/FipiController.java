package com.B0cka.ege.controller;

import com.B0cka.ege.dto.response.TaskTypeStats;
import com.B0cka.ege.dto.response.TasksStats;
import com.B0cka.ege.service.FipiPipelineService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;


@RestController
@RequiredArgsConstructor
@RequestMapping("/api/pipeline")
@Slf4j
public class FipiController {

    private final FipiPipelineService fipiPipelineService;

    @PreAuthorize("hasRole('GOD_MODE')")
    @PostMapping("/load-all")
    public ResponseEntity<String> runLoader(@RequestParam(defaultValue = "10") int batchSize, @RequestParam String subject) {
        CompletableFuture.runAsync(() ->
                fipiPipelineService.loadAndSaveFipiTasks(batchSize, subject)
        );
        return ResponseEntity.ok("Loader started in background. Check logs for progress.");
    }

    @PreAuthorize("hasRole('GOD_MODE')")
    @PostMapping("/classify-all")
    public ResponseEntity<String> runClassification(@RequestParam(defaultValue = "50") int batchSize, @RequestParam String subject) {
        CompletableFuture.runAsync(() ->
                fipiPipelineService.classifierAndSaveFipiTasks(batchSize, subject)
        );
        return ResponseEntity.ok("Classification started in background. Check logs for progress.");
    }

    @PreAuthorize("hasRole('GOD_MODE')")
    @PostMapping("/solve-type")
    public ResponseEntity<String> runSolver(@RequestParam(defaultValue = "50") int batchSize, @RequestParam String type, @RequestParam(defaultValue = "math") String subject) {
        log.info(subject);
        CompletableFuture.runAsync(() ->
                fipiPipelineService.solveAndSaveFipiTasks(batchSize, type, subject)
        );
        return ResponseEntity.ok("Solver started in background. Check logs for progress.");
    }

    @PreAuthorize("hasRole('GOD_MODE')")
    @GetMapping("/stats-of-tasks")
    public List<TasksStats> statsOfTask(@RequestParam String source, @RequestParam String subject, @RequestParam Long grade){
        return fipiPipelineService.statsOfTask(source, subject, grade);
    }

    @PreAuthorize("hasRole('GOD_MODE')")
    @GetMapping("/task-stats")
    public ResponseEntity<List<TaskTypeStats>> getTaskStats(
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) Long grade
    ) {
        return ResponseEntity.ok(fipiPipelineService.getTaskTypeStats(subject, grade));
    }


}
