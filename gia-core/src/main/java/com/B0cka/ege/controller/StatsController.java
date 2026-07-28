package com.B0cka.ege.controller;

import com.B0cka.ege.dto.response.EventStatsDto;
import com.B0cka.ege.service.StatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/stats")
@RequiredArgsConstructor
public class StatsController {

    private final StatsService statsService;

    @PreAuthorize("hasRole('GOD_MODE')")
    @GetMapping
    public EventStatsDto getStats(
            @RequestParam(required = false) Long grade,
            @RequestParam(required = false) String subject,
            @RequestParam(defaultValue = "24") Integer hours
    ) {
        return statsService.getStats(grade, subject, hours);
    }
}