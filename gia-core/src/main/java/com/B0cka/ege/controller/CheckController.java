package com.B0cka.ege.controller;

import com.B0cka.ege.dto.request.CheckPreservationRequestDto;
import com.B0cka.ege.dto.response.SolvedTaskHistoryDto;
import com.B0cka.ege.service.CheckService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/progress")
@RequiredArgsConstructor
public class CheckController {

    private final CheckService checkService;

    @PostMapping("/preservation")
    public ResponseEntity<Void> saveProgress(@RequestBody CheckPreservationRequestDto checkPreservationRequestDto) {
        checkService.saveProgress(checkPreservationRequestDto);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/history")
    public ResponseEntity<List<SolvedTaskHistoryDto>> getHistory(
            @RequestParam(required = false) Long grade,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String source,
            @RequestParam(defaultValue = "2") Integer hours
    ) {
        return ResponseEntity.ok(
                checkService.getHistory(grade, subject, source, hours)
        );
    }
}