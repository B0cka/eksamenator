package com.B0cka.ege.controller;

import com.B0cka.ege.dto.response.TaskDto;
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

    @PreAuthorize("hasRole('USER') or hasRole('CONUSER') or hasRole('GOD_MODE')")
    @GetMapping("/tasks/{type}/{count}/{subject}")
    public List<TaskDto> getTasks(
            @PathVariable String type,
            @PathVariable int count,
            @PathVariable String subject
    ) {
        return taskService.generateUniqueVariantByGradeAndTypeAndSubject(11L, type, count, subject);
    }

    @PreAuthorize("hasRole('USER') or hasRole('CONUSER') or hasRole('GOD_MODE')")
    @GetMapping("/task/{taskId}/{subject}")
    public TaskDto getTaskById(@PathVariable String taskId, @PathVariable String subject) {
        return taskService.getTaskByExternalIdAndGradeAndSubject(taskId, 11L, subject);
    }

}