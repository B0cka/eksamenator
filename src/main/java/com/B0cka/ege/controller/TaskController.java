package com.B0cka.ege.controller;

import com.B0cka.ege.dto.TaskDto;
import com.B0cka.ege.service.TaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/ege")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    @GetMapping("/{userId}/{type}/{count}")
    public List<TaskDto> getTasks(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @PathVariable String userId,
            @PathVariable String type,
            @PathVariable int count
    ) {
        String effectiveUserId = (headerUserId != null && !headerUserId.isBlank())
                ? headerUserId
                : userId;

        return taskService.generateUniqueVariant(effectiveUserId, type, count);

    }

    @GetMapping("/tasks/{taskId}")
    public TaskDto getTaskById(
            @RequestHeader(value = "X-User-Id", required = false, defaultValue = "1") String headerUserId,
            @PathVariable String taskId
    ) {

        return taskService.getTaskById(taskId);
    }
}