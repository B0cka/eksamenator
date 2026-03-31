package com.B0cka.ege.controller;

import com.B0cka.ege.dto.response.AuthResponseDto;
import com.B0cka.ege.dto.request.user.UpdateProfileDto;
import com.B0cka.ege.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @PutMapping("/me")
    public ResponseEntity<AuthResponseDto> updateProfile(
            @Valid @RequestBody UpdateProfileDto dto
    ) {
        return ResponseEntity.ok(userService.updateProfile(dto));
    }
}