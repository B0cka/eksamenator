package com.B0cka.ege.controller;

import com.B0cka.ege.dto.TaskDto;
import com.B0cka.ege.service.TaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/ege")
@RequiredArgsConstructor
public class EgeTaskController {

    private final TaskService taskService;

    @PreAuthorize("hasRole('USER') or hasRole('CONUSER')")
    @GetMapping("/tasks/{type}/{count}")
    public List<TaskDto> getTasks(
            @PathVariable String type,
            @PathVariable int count
    ) {
        return taskService.generateUniqueVariantByGrade(11L, type, count);
    }

    @PreAuthorize("hasRole('USER') or hasRole('CONUSER')")
    @GetMapping("/task/{taskId}")
    public TaskDto getTaskById(@PathVariable String taskId) {
        return taskService.getTaskByIdAndGrade(taskId, 11L);
    }

    @PreAuthorize("hasRole('ADMIN') or hasRole('CONUSER')")
    @GetMapping("/admin/test")
    public String adminTest() {
        return "admin";
    }
}