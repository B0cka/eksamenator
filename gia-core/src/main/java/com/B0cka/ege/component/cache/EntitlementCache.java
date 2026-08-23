package com.B0cka.ege.component.cache;

import com.B0cka.ege.entity.EntitlementEntity;
import com.B0cka.ege.repository.EntitlementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class EntitlementCache {

    private final RedisTemplate<String, String> redisTemplate;
    private final EntitlementRepository repository;

    private static final String KEY_PREFIX = "payment:role:";
    private static final long CACHE_TTL_HOURS = 2;
    private static final String NONE_MARKER = "NONE";

    public String getPaymentRole(String externalId) {
        String key = buildKey(externalId);
        String cached = redisTemplate.opsForValue().get(key);

        if (cached != null) {
            if (NONE_MARKER.equals(cached)) return null;
            try {
                return cached;
            } catch (IllegalArgumentException e) {
                log.warn("Unknown cached role '{}' for {}, falling back to DB",
                        cached, externalId);
            }
        }

        Optional<EntitlementEntity> existing =
                repository.findByUserExternalId(externalId);

        if (existing.isEmpty() || existing.get().getExpiresAt().isBefore(Instant.now())) {
            redisTemplate.opsForValue().set(key, NONE_MARKER,
                    CACHE_TTL_HOURS, TimeUnit.HOURS);
            return null;
        }

        String role = existing.get().getPlanCode();
        redisTemplate.opsForValue().set(key, role,
                CACHE_TTL_HOURS, TimeUnit.HOURS);
        return role;
    }

    public void evict(String externalId) {
        redisTemplate.delete(buildKey(externalId));
        log.info("EntitlementCache evicted for externalId={}", externalId);
    }

    public void setPaymentRole(String externalId, String planCode){
        String key = buildKey(externalId);
        redisTemplate.opsForValue().set(key, planCode,
                CACHE_TTL_HOURS, TimeUnit.HOURS);
    }

    private String buildKey(String externalId) {
        return KEY_PREFIX + externalId;
    }
}