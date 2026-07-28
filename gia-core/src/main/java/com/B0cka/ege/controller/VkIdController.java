package com.B0cka.ege.controller;

import com.B0cka.ege.dto.response.AuthResponseDtoWithDetails;
import com.B0cka.ege.dto.vk.VkUserInfo;
import com.B0cka.ege.service.AuthService;
import com.B0cka.ege.service.VkOAuthService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.time.Duration;

@RestController
@RequestMapping("/api/auth/vk")
@RequiredArgsConstructor
@Slf4j
public class VkIdController {

    private final VkOAuthService vkOAuthService;
    private final AuthService authService;

    @Value("${vk.frontend-success-url}")
    private String frontendSuccessUrl;

    @Value("${vk.frontend-error-url}")
    private String frontendErrorUrl;

    @GetMapping("/login")
    public void initiateVkLogin(HttpServletResponse response) throws IOException {
        String authUrl = vkOAuthService.buildAuthorizationUrl();
        response.sendRedirect(authUrl);
    }

    @GetMapping("/callback")
    public void handleVkCallback(
            @RequestParam(value = "code", required = false) String code,
            @RequestParam(value = "error", required = false) String error,
            @RequestParam(value = "state", required = false) String state,
            @RequestParam(value = "device_id", required = false) String deviceId,
            HttpServletResponse response) throws IOException {

        if (error != null || code == null || state == null || deviceId == null) {
            log.warn("VK OAuth callback missing params or error: {}", error);
            response.sendRedirect(frontendErrorUrl + "?reason=invalid_params");
            return;
        }

        try {

            VkUserInfo vkUser = vkOAuthService.processCallback(code, state, deviceId);
            log.info("VK User authenticated: email={}, vkId={}", vkUser.getEmail(), vkUser.getUserId());

            AuthResponseDtoWithDetails appResponse = authService.loginOrRegisterVkUser(vkUser);

            ResponseCookie cookie = ResponseCookie.from("refreshToken", appResponse.getRefreshToken())
                    .httpOnly(true)
                    .secure(true)
                    .sameSite("None")
                    .path("/")
                    .maxAge(Duration.ofDays(60))
                    .build();

            response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
            response.sendRedirect(frontendSuccessUrl);

        } catch (SecurityException e) {
            log.warn("Security validation failed during VK callback: {}", e.getMessage());
            response.sendRedirect(frontendErrorUrl + "?reason=csrf");
        } catch (Exception e) {
            log.error("Unexpected error during VK callback", e);
            response.sendRedirect(frontendErrorUrl + "?reason=server_error");
        }
    }
}