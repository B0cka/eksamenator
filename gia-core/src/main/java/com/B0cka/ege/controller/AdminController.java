package com.B0cka.ege.controller;

import com.B0cka.ege.dto.request.LoadLinkDto;

import com.B0cka.ege.service.AdminServiceLink;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminServiceLink adminServiceLink;

    @PostMapping("/load-reshu")
    public ResponseEntity<String> loadReshuEge(@RequestBody LoadLinkDto dto) {

        adminServiceLink.parseAndSaveAsync(dto.getLinks());

        return ResponseEntity.ok("Задачи приняты! Парсинг запущен в фоне");
    }
}