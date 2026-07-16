package com.B0cka.ege.controller;

import com.B0cka.ege.dto.response.TaskDtoForStats;
import com.B0cka.ege.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/analytics")
// TODO: обязательно добавить новую роль
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/weaknesses")
    List<TaskDtoForStats> getStatsOfWeakness(
            @RequestParam Long grade,
            @RequestParam String subject
    ) {
        return analyticsService.getStatsOfWeakness(grade, subject);
    }


}
