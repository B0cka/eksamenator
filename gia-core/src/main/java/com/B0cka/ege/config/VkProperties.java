package com.B0cka.ege.config;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

@Data
@Validated
@Configuration
@ConfigurationProperties(prefix = "vk")
public class VkProperties {

    @NotBlank
    private String clientId;

    @NotBlank
    private String ip;

    @NotBlank
    private String serviceToken;

    @NotBlank
    private String redirectUri;

    @NotBlank
    private String frontendSuccessUrl;

    @NotBlank
    private String frontendErrorUrl;

    private Urls urls = new Urls();

    @Data
    public static class Urls {
        private String authorize = "https://id.vk.ru/authorize";
        private String auth = "https://id.vk.ru/oauth2/auth";
        private String userInfo = "https://id.vk.ru/oauth2/user_info";
        private String logout = "https://id.vk.ru/oauth2/logout";
        private String revoke = "https://id.vk.ru/oauth2/revoke";
    }
}