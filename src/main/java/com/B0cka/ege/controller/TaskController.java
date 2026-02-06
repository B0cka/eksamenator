package com.B0cka.ege.controller;

import com.B0cka.ege.dto.TaskDto;
import com.B0cka.ege.service.TaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/ege")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    @GetMapping("/{userId}/{type}/{count}")
    public List<TaskDto> getTasks(
            @PathVariable String userId,
            @PathVariable String type,
            @PathVariable int count
    ) {
        return taskService.generateUniqueVariant(userId, type, count);
    }
}