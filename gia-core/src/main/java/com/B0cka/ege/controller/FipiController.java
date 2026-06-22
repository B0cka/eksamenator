package com.B0cka.ege.controller;

import com.B0cka.ege.dto.response.TaskDto;
import com.B0cka.ege.service.FipiPipelineService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.concurrent.CompletableFuture;


@Controller
@RequiredArgsConstructor
@RequestMapping("/api/pipeline")
public class FipiController {

    private final FipiPipelineService fipiPipelineService;

    @PostMapping("/load-all")
    public ResponseEntity<String> runLoader(@RequestParam(defaultValue = "10") int batchSize) {
        CompletableFuture.runAsync(() ->
                fipiPipelineService.loadAndSaveFipiTasks(batchSize)
        );
        return ResponseEntity.ok("Loader started in background. Check logs for progress.");
    }

    @PostMapping("/classify-all")
    public ResponseEntity<String> runClassification(@RequestParam(defaultValue = "50") int batchSize) {
        CompletableFuture.runAsync(() ->
                fipiPipelineService.classifierAndSaveFipiTasks(batchSize)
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

}
