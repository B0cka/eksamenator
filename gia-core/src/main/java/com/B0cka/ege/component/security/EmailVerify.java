package com.B0cka.ege.component.security;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
public class EmailVerify {

    private final RedisTemplate<String, String> redisTemplate;

    private static final String PREFIX = "verify:";

    public void saveToken(String token, String userId) {
        redisTemplate.opsForValue()
                .set(PREFIX + token, userId, 12, TimeUnit.HOURS);
    }

    public String getUserId(String token) {
        return redisTemplate.opsForValue()
                .get(PREFIX + token);
    }

    public void deleteToken(String token) {
        redisTemplate.delete(PREFIX + token);
    }
}
