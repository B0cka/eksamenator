package com.B0cka.ege.controller;

import com.B0cka.ege.dto.TaskDto;
import com.B0cka.ege.service.TaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/ege")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    @GetMapping("/userId/{type}/{count}")
    public List<TaskDto> getTasks(
            @PathVariable String type,
            @PathVariable int count
    ) {

        return taskService.generateUniqueVariant(type, count);

    }

    @GetMapping("/tasks/{taskId}")
    public TaskDto getTaskById(
            @PathVariable String taskId
    ) {

        return taskService.getTaskById(taskId);
    }
}