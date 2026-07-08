package com.B0cka.ege.component.cache;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class VkOAuthCache {
    private final RedisTemplate<String, String> redisTemplate;

    public void setVkAuthState(String state, String codeVerifier, Integer time, TimeUnit timeUnit) {
        redisTemplate.opsForValue().set("vk_auth:" + state, codeVerifier, time, timeUnit);
    }

    public String getVkAuthVerifier(String state) {
        return redisTemplate.opsForValue().get("vk_auth:" + state);
    }

    public void deleteVkAuthState(String state) {
        redisTemplate.delete("vk_auth:" + state);
    }
}
