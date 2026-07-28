package com.B0cka.ege.component.security;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RedisTemplate<String, String> redisTemplate;

    @Value("${refresh.token.days}")
    private long REFRESH_TTL_DAYS;

    public String createRefreshToken(String userId) {
        String refreshToken = UUID.randomUUID().toString();

        redisTemplate.opsForValue()
                .set("refresh:" + refreshToken, userId,
                        REFRESH_TTL_DAYS, TimeUnit.DAYS);

        return refreshToken;
    }

    public String validateRefreshToken(String refreshToken) {
        return redisTemplate.opsForValue()
                .get("refresh:" + refreshToken);
    }

    public void deleteRefreshToken(String refreshToken) {
        redisTemplate.delete("refresh:" + refreshToken);
    }
}
