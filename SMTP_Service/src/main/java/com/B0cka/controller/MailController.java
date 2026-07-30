package com.B0cka.controller;

import com.B0cka.common.dto.EmailRequest;
import com.B0cka.service.MailService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/mail")
@RequiredArgsConstructor
@Slf4j
public class MailController {

    private final MailService mailService;

    @PostMapping("/send")
    public ResponseEntity<String> sendEmail(@Valid @RequestBody EmailRequest request) {
        log.info("HI FROM CONTROLLER {}", request);
        mailService.sendSimpleMessage(
                request.to(),
                request.subject(),
                request.text()
        );
        return ResponseEntity.ok("Email sent successfully");
    }
}