package com.B0cka.ege.controller;

import com.B0cka.ege.component.security.JwtService;
import com.B0cka.ege.component.security.RefreshTokenService;
import com.B0cka.ege.dto.AuthResponseDto;
import com.B0cka.ege.dto.AuthResponseDtoWIthDet;
import com.B0cka.ege.dto.ConUserDto;
import com.B0cka.ege.dto.UpdateProfileDto;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.repository.UserRepository;
import com.B0cka.ege.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Аутентификация", description = "Управление гостевым входом и профилем")
@Validated
public class AuthController {

    private final UserService userService;
    private final RefreshTokenService refreshTokenService;
    private final JwtService jwtService;
    private final UserRepository userRepository;

    @PostMapping("/guest")
    @Operation(
            summary = "Создать гостя",
            description = "Генерирует уникальный userId, логин и пароль. Пароль отдать юзеру, сохранить в localStorage!"
    )
    public ResponseEntity<AuthResponseDtoWIthDet> registerGuest() {
        AuthResponseDtoWIthDet authResponseDtoWIthDet = userService.registerGuest();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        ResponseCookie.from("refreshToken", authResponseDtoWIthDet.getRefreshToken())
                                .httpOnly(true)
                                .path("/")
                                .secure(true)
                                .sameSite("None")
                                .maxAge(Duration.ofDays(60))
                                .build()
                                .toString())
                .body(authResponseDtoWIthDet);
    }

    @PutMapping("/me")
    @Operation(summary = "Обновить профиль", description = "Меняет имя или пароль юзера")
    public ResponseEntity<AuthResponseDto> updateProfile(
            @RequestBody UpdateProfileDto dto
    ) {
        return ResponseEntity.ok(userService.updateProfile(dto));
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(
            @CookieValue("refreshToken") String refreshToken
    ) {

        String userId = refreshTokenService.validateRefreshToken(refreshToken);

        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        UserEntity user = userRepository.findByExternalId(userId).orElseThrow();

        refreshTokenService.deleteRefreshToken(refreshToken);

        String newAccess = jwtService.generateToken(user.getExternalId(), user.getRoles());
        String newRefresh = refreshTokenService.createRefreshToken(userId);

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        ResponseCookie.from("refreshToken", newRefresh)
                                .httpOnly(true)
                                .path("/")
                                .secure(true)
                                .sameSite("Strict")
                                .maxAge(Duration.ofDays(60))
                                .build()
                                .toString())
                .body(Map.of("accessToken", newAccess));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(
            @CookieValue(value = "refreshToken", required = false) String refreshToken
    ) {

        if (refreshToken != null) {
            refreshTokenService.deleteRefreshToken(refreshToken);
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        ResponseCookie.from("refreshToken", "")
                                .httpOnly(true)
                                .secure(true)
                                .sameSite("Strict")
                                .path("/")
                                .maxAge(0)
                                .build()
                                .toString())
                .build();
    }

    @PostMapping("/conscious/login")
    public ResponseEntity<?> createConUser(@Valid ConUserDto conUserDto){

    }

}