package com.B0cka.ege.controller;

import com.B0cka.ege.dto.AuthResponseDto;
import com.B0cka.ege.dto.UpdateProfileDto;
import com.B0cka.ege.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Аутентификация", description = "Управление гостевым входом и профилем")
public class AuthController {

    private final UserService userService;

    @PostMapping("/guest")
    @Operation(
            summary = "Создать гостя",
            description = "Генерирует уникальный userId, логин и пароль. Пароль отдать юзеру, сохранить в localStorage!"
    )
    public ResponseEntity<AuthResponseDto> registerGuest() {
        return ResponseEntity.ok(userService.registerGuest());
    }

    @PutMapping("/me")
    @Operation(summary = "Обновить профиль", description = "Меняет имя или пароль юзера")
    public ResponseEntity<AuthResponseDto> updateProfile(
            @RequestHeader("X-User-Id") String userId,
            @RequestBody UpdateProfileDto dto
    ) {
        return ResponseEntity.ok(userService.updateProfile(userId, dto));
    }
}