package com.B0cka.ege.controller;

import com.B0cka.ege.dto.request.LoadLinkDto;

import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.service.AdminServiceLink;
import com.B0cka.ege.service.TaskExportService;
import com.B0cka.ege.service.TaskImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminServiceLink adminServiceLink;
    private final TaskExportService taskExportService;
    private final TaskImportService taskImportService;

    @PostMapping("/load-reshu")
    public ResponseEntity<String> loadReshuEge(@RequestBody LoadLinkDto dto) {

        adminServiceLink.parseAndSaveAsync(dto.getLinks());

        return ResponseEntity.ok("Задачи приняты! Парсинг запущен в фоне");
    }

    @GetMapping("/export/tasks")
    public ResponseEntity<List<TaskEntity>> exportTasks(
            @RequestParam(defaultValue = "1000") int batchSize,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) Long grade,
            @RequestParam(required = false) String source
    ) {
        List<TaskEntity> tasks = taskExportService.exportSolvedTasks(batchSize, subject, grade, source);
        return ResponseEntity.ok(tasks);
    }

    @PostMapping("/import/tasks/json")
    public ResponseEntity<String> importTasksFromJson(
            @RequestBody List<TaskEntity> tasks
    ) {
        int imported = taskImportService.importTasksFromJson(tasks);
        return ResponseEntity.ok("Импортировано задач: " + imported);
    }


}