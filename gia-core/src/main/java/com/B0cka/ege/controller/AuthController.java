package com.B0cka.ege.controller;

import com.B0cka.ege.dto.response.AuthResponseDtoWithDetails;
import com.B0cka.ege.dto.request.user.ConUserDto;
import com.B0cka.ege.dto.request.user.LoginRequestDto;
import com.B0cka.ege.service.LocalAuthService;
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

    private final LocalAuthService localAuthService;

    @PostMapping("/guest")
    public ResponseEntity<AuthResponseDtoWithDetails> registerGuest() {
        AuthResponseDtoWithDetails response = localAuthService.registerGuest();
        String token = response.getRefreshToken();
        response.setRefreshToken("");
        return buildAuthResponse(response, token);
    }

    @PostMapping("/conscious")
    public ResponseEntity<AuthResponseDtoWithDetails> createConscious(
            @Valid @RequestBody ConUserDto dto
    ) {
        AuthResponseDtoWithDetails response = localAuthService.createConUser(dto);
        String token = response.getRefreshToken();
        response.setRefreshToken("");
        return buildAuthResponse(response, token);
    }

    @GetMapping("/verify")
    public ResponseEntity<AuthResponseDtoWithDetails> verify(
            @RequestParam String token
    ) {
        AuthResponseDtoWithDetails response = localAuthService.verifyEmail(token);
        log.info("RESPONSE {}" , response);
        String tokenService = response.getRefreshToken();
        response.setRefreshToken("");
        return buildAuthResponse(response, tokenService);
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponseDtoWithDetails> refresh(
            @CookieValue("refreshToken") String refreshToken
    ) {

        AuthResponseDtoWithDetails response = localAuthService.refresh(refreshToken);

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
        localAuthService.logout(refreshToken);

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
    public ResponseEntity<AuthResponseDtoWithDetails> authoriseUser(@RequestBody @Valid LoginRequestDto conUserDto){

        AuthResponseDtoWithDetails response = localAuthService.authoriseUser(conUserDto);

        String newRefresh = response.getRefreshToken();
        response.setRefreshToken("");

        return buildAuthResponse(response, newRefresh);

    }

    private ResponseEntity<AuthResponseDtoWithDetails> buildAuthResponse(AuthResponseDtoWithDetails response, String token) {

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        ResponseCookie.from("refreshToken", token)ц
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