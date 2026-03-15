package com.B0cka.ege.controller;

import com.B0cka.ege.dto.AuthResponseDtoWIthDet;
import com.B0cka.ege.dto.ConUserDto;
import com.B0cka.ege.dto.LoginRequestDto;
import com.B0cka.ege.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/guest")
    public ResponseEntity<AuthResponseDtoWIthDet> registerGuest() {
        AuthResponseDtoWIthDet response = authService.registerGuest();
        String token = response.getRefreshToken();
        response.setRefreshToken("");
        return buildAuthResponse(response, token);
    }

    @PostMapping("/conscious")
    public ResponseEntity<AuthResponseDtoWIthDet> createConscious(
            @Valid @RequestBody ConUserDto dto
    ) {
        AuthResponseDtoWIthDet response = authService.createConUser(dto);
        String token = response.getRefreshToken();
        response.setRefreshToken("");
        return buildAuthResponse(response, token);
    }

    @GetMapping("/verify")
    public ResponseEntity<AuthResponseDtoWIthDet> verify(
            @RequestParam String token
    ) {
        AuthResponseDtoWIthDet response = authService.verifyEmail(token);
        log.info("RESPONSE {}" , response);
        String tokenService = response.getRefreshToken();
        response.setRefreshToken("");
        return buildAuthResponse(response, tokenService);
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponseDtoWIthDet> refresh(
            @CookieValue("refreshToken") String refreshToken
    ) {

        AuthResponseDtoWIthDet response = authService.refresh(refreshToken);

        String newRefresh = response.getRefreshToken();
        response.setRefreshToken("");

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        ResponseCookie.from("refreshToken", newRefresh)
                                .httpOnly(true)
                                .secure(true)
                                .sameSite("None")
                                .path("/")
                                .maxAge(Duration.ofDays(60))
                                .build()
                                .toString())
                .body(response);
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

    @PostMapping("/authorise")
    public ResponseEntity<AuthResponseDtoWIthDet> authoriseUser(@RequestBody @Valid LoginRequestDto conUserDto){

        AuthResponseDtoWIthDet response = authService.authoriseUser(conUserDto);

        String newRefresh = response.getRefreshToken();
        response.setRefreshToken("");

        return buildAuthResponse(response, newRefresh);

    }

    private ResponseEntity<AuthResponseDtoWIthDet> buildAuthResponse(AuthResponseDtoWIthDet response, String token) {

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        ResponseCookie.from("refreshToken", token)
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