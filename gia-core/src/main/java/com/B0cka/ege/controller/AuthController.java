package com.B0cka.ege.controller;

import com.B0cka.ege.dto.AuthResponseDto;
import com.B0cka.ege.dto.AuthResponseDtoWIthDet;
import com.B0cka.ege.dto.ConUserDto;
import com.B0cka.ege.service.AuthService;
import com.B0cka.ege.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/guest")
    public ResponseEntity<AuthResponseDtoWIthDet> registerGuest() {
        AuthResponseDtoWIthDet response = authService.registerGuest();
        return buildAuthResponse(response);
    }

    @PostMapping("/conscious")
    public ResponseEntity<AuthResponseDtoWIthDet> createConscious(
            @Valid @RequestBody ConUserDto dto
    ) {
        AuthResponseDtoWIthDet response = authService.createConUser(dto);
        return buildAuthResponse(response);
    }

    @GetMapping("/verify")
    public ResponseEntity<AuthResponseDtoWIthDet> verify(
            @RequestParam String token
    ) {
        AuthResponseDtoWIthDet response = authService.verifyEmail(token);
        return buildAuthResponse(response);
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponseDto> refresh(
            @CookieValue("refreshToken") String refreshToken
    ) {
        AuthResponseDto response = authService.refresh(refreshToken);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(value = "refreshToken", required = false) String refreshToken
    ) {
        authService.logout(refreshToken);

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        ResponseCookie.from("refreshToken", "")
                                .httpOnly(true)
                                .secure(true)
                                .sameSite("None")
                                .path("/")
                                .maxAge(0)
                                .build()
                                .toString())
                .build();
    }

    private ResponseEntity<AuthResponseDtoWIthDet> buildAuthResponse(AuthResponseDtoWIthDet response) {

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        ResponseCookie.from("refreshToken", response.getRefreshToken())
                                .httpOnly(true)
                                .secure(true)
                                .sameSite("None")
                                .path("/")
                                .maxAge(Duration.ofDays(60))
                                .build()
                                .toString())
                .body(response);
    }
}