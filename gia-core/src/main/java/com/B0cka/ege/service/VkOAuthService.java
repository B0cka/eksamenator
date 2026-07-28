package com.B0cka.ege.service;


import com.B0cka.ege.entity.VkUserInfo;

public interface VkOAuthService {

    String buildAuthorizationUrl();

    VkUserInfo processCallback(String code, String state, String deviceId);

    void logoutFromVk(String accessToken);
}