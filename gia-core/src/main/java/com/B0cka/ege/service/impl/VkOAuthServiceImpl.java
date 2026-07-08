package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.cache.VkOAuthCache;
import com.B0cka.ege.component.security.CredentialGenerator;
import com.B0cka.ege.dto.vk.VkInitLoginDto;
import com.B0cka.ege.dto.vk.VkTokenResponse;
import com.B0cka.ege.dto.vk.VkUserInfo;
import com.B0cka.ege.dto.vk.VkUserInfoResponse;
import com.B0cka.ege.service.VkOAuthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class VkOAuthServiceImpl implements VkOAuthService {

    private final RestTemplate restTemplate;
    private final VkOAuthCache vkOAuthCache;

    @Value("${vk.client-id}")
    private String clientId;

    @Value("${vk.service-token:}")
    private String serviceToken;

    @Value("${vk.redirect-uri}")
    private String redirectUri;

    private static final String VK_AUTH_URL = "https://id.vk.ru/oauth2/auth";
    private static final String VK_USER_INFO_URL = "https://id.vk.ru/oauth2/user_info";
    private static final String VK_AUTHORIZE_URL = "https://id.vk.ru/authorize";
    private static final String VK_LOGOUT_URL = "https://id.vk.ru/oauth2/logout";

    @Override
    public String buildAuthorizationUrl() {
        String state = UUID.randomUUID().toString().replace("-", "");
        String codeVerifier = CredentialGenerator.generateRandomString(64);

        try {
            String codeChallenge = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(MessageDigest.getInstance("SHA-256")
                            .digest(codeVerifier.getBytes(StandardCharsets.US_ASCII)));

            vkOAuthCache.setVkAuthState(state, codeVerifier, 10, TimeUnit.MINUTES);

            return String.format(
                    "%s?response_type=code&client_id=%s&redirect_uri=%s" +
                            "&state=%s&code_challenge=%s&code_challenge_method=S256" +
                            "&scope=vkid.personal_info email&scheme=light",
                    VK_AUTHORIZE_URL,
                    clientId,
                    URLEncoder.encode(redirectUri, StandardCharsets.UTF_8),
                    state,
                    codeChallenge
            );

        } catch (Exception e) {
            log.error("Ошибка генерации PKCE", e);
            throw new RuntimeException("Не удалось инициализировать VK OAuth", e);
        }
    }

    @Override
    public VkUserInfo processCallback(String code, String state, String deviceId) {

        String savedVerifier = vkOAuthCache.getVkAuthVerifier(state);
        if (savedVerifier == null) {
            log.warn("Invalid or expired VK state: {}", state);
            throw new SecurityException("VK state is invalid or expired (CSRF protection)");
        }

        vkOAuthCache.deleteVkAuthState(state);

        VkTokenResponse vkTokens = exchangeCodeForTokens(code, state, savedVerifier, deviceId);

        return fetchUserInfo(vkTokens.getAccessToken());
    }

    private VkTokenResponse exchangeCodeForTokens(String code, String state, String codeVerifier, String deviceId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("grant_type", "authorization_code");
        params.add("code", code);
        params.add("code_verifier", codeVerifier);
        params.add("redirect_uri", redirectUri);
        params.add("client_id", clientId);
        params.add("device_id", deviceId);
        params.add("state", state);

        if (serviceToken != null && !serviceToken.isBlank()) {
            params.add("service_token", serviceToken);
        }

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(params, headers);

        try {
            ResponseEntity<VkTokenResponse> response = restTemplate.postForEntity(
                    VK_AUTH_URL, request, VkTokenResponse.class);
            return response.getBody();
        } catch (Exception e) {
            log.error("Ошибка обмена кода на токены VK", e);
            throw new RuntimeException("Не удалось обменять код VK на токены", e);
        }
    }

    private VkUserInfo fetchUserInfo(String accessToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("access_token", accessToken);
        params.add("client_id", clientId);

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(params, headers);

        try {
            ResponseEntity<VkUserInfoResponse> response = restTemplate.postForEntity(
                    VK_USER_INFO_URL, request, VkUserInfoResponse.class);

            if (response.getBody() == null || response.getBody().getUser() == null) {
                throw new RuntimeException("Не удалось получить данные пользователя из VK");
            }

            return response.getBody().getUser();
        } catch (Exception e) {
            log.error("Ошибка получения данных пользователя из VK", e);
            throw new RuntimeException("Не удалось получить данные пользователя из VK", e);
        }
    }

    @Override
    public void logoutFromVk(String accessToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("access_token", accessToken);
        params.add("client_id", clientId);

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(params, headers);

        try {
            restTemplate.postForEntity(VK_LOGOUT_URL, request, String.class);
            log.info("Сессия VK успешно завершена");
        } catch (Exception e) {
            log.error("Ошибка завершения сессии VK", e);
        }
    }


}