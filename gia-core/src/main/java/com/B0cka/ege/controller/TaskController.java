package com.B0cka.ege.controller;

import com.B0cka.ege.dto.response.TaskDto;
import com.B0cka.ege.ex.NotFoundException;
import com.B0cka.ege.service.TaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;


@RestController
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    @PreAuthorize("hasRole('USER') or hasRole('CONUSER') or hasRole('GOD_MODE')")
    @GetMapping("{grade}/tasks/{type}/{count}/{subject}")
    public List<TaskDto> getTasks(
            @PathVariable String type,
            @PathVariable int count,
            @PathVariable String subject,
            @PathVariable String grade,
            @RequestParam(required = false) String source) {

        return switch (grade) {
            case "ege" -> taskService.generateUniqueVariantByGradeAndTypeAndSubject(11L, type, count, subject, source);
            case "oge" -> taskService.generateUniqueVariantByGradeAndTypeAndSubject(9L, type, count, subject, source);
            default -> throw new NotFoundException("Неизвестный grade = " + grade);
        };

    }

    @PreAuthorize("hasRole('USER') or hasRole('CONUSER') or hasRole('GOD_MODE')")
    @GetMapping("{grade}/task/{taskId}/{subject}")
    public TaskDto getTaskById(@PathVariable String taskId,
                               @PathVariable String subject,
                               @PathVariable String grade,
                               @RequestParam(required = false) String source) {

        return switch (grade) {
            case "ege" -> taskService.getTaskByExternalIdAndGradeAndSubject(taskId, 11L, subject, source);
            case "oge" -> taskService.getTaskByExternalIdAndGradeAndSubject(taskId, 9L, subject, source);
            default -> throw new NotFoundException("Неизвестный grade = " + grade);
        };

    }
}