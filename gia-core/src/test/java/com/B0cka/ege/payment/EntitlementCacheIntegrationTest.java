package com.B0cka.ege.payment;

import com.B0cka.ege.component.cache.EntitlementCache;
import com.B0cka.ege.entity.EntitlementEntity;
import com.B0cka.ege.enums.PaymentRoleEnum;
import com.B0cka.ege.repository.EntitlementRepository;
import db.PostgresContainerHolder;
import db.RedisContainerHolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportTestcontainers({PostgresContainerHolder.class, RedisContainerHolder.class})
class EntitlementCacheIntegrationTest {


    @TestConfiguration
    static class RedisTestConfig {
        @Bean
        @Primary
        public RedisTemplate<String, String> stringRedisTemplateOverride(RedisConnectionFactory connectionFactory) {
            RedisTemplate<String, String> template = new RedisTemplate<>();
            template.setConnectionFactory(connectionFactory);
            template.setKeySerializer(new StringRedisSerializer());
            template.setValueSerializer(new StringRedisSerializer());
            return template;
        }
    }

    @Autowired
    private EntitlementCache entitlementCache;

    @Autowired
    private EntitlementRepository entitlementRepository;

    @Autowired
    private StringRedisTemplate template;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final String EXTERNAL_ID = "test-user-123";
    private static final String PLAN_CODE = "pro_month";
    private static final String KEY_PREFIX = "payment:role:";

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM entitlements");
        template.delete(KEY_PREFIX + EXTERNAL_ID);
    }

    @Test
    @DisplayName("getPaymentRole: DB empty -> returns null and caches NONE marker")
    void getPaymentRole_emptyDb_returnsNullAndCachesNone() {
        String role = entitlementCache.getPaymentRole(EXTERNAL_ID);

        assertThat(role).isNull();

        String cached = template.opsForValue().get(KEY_PREFIX + EXTERNAL_ID);
        assertThat(cached).isEqualTo("NONE");
    }

    @Test
    @DisplayName("getPaymentRole: DB has expired entitlement -> returns null and caches NONE")
    void getPaymentRole_expiredEntitlement_returnsNullAndCachesNone() {
        EntitlementEntity entity = EntitlementEntity.builder()
                .userExternalId(EXTERNAL_ID)
                .planCode(PLAN_CODE)
                .expiresAt(Instant.now().minus(1, ChronoUnit.DAYS))
                .sourcePaymentId(UUID.randomUUID())
                .build();
        entitlementRepository.save(entity);

        String role = entitlementCache.getPaymentRole(EXTERNAL_ID);

        assertThat(role).isNull();
        String cached = template.opsForValue().get(KEY_PREFIX + EXTERNAL_ID);
        assertThat(cached).isEqualTo("NONE");
    }

    @Test
    @DisplayName("getPaymentRole: DB has active entitlement -> returns role and caches it")
    void getPaymentRole_activeEntitlement_returnsRoleAndCachesIt() {
        EntitlementEntity entity = EntitlementEntity.builder()
                .userExternalId(EXTERNAL_ID)
                .planCode(PLAN_CODE)
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                .sourcePaymentId(UUID.randomUUID())
                .build();
        entitlementRepository.save(entity);

        String role = entitlementCache.getPaymentRole(EXTERNAL_ID);

        assertThat(role).isEqualTo(PaymentRoleEnum.ROLE_SWAGA_PAYMENT.toString());
        String cached = template.opsForValue().get(KEY_PREFIX + EXTERNAL_ID);
        assertThat(cached).isEqualTo(PaymentRoleEnum.ROLE_SWAGA_PAYMENT.toString());
    }

    @Test
    @DisplayName("getPaymentRole: Cache hit (active role) -> returns cached role without DB call")
    void getPaymentRole_cacheHitActive_returnsCached() {
        template.opsForValue().set(KEY_PREFIX + EXTERNAL_ID, "premium_year");

        String role = entitlementCache.getPaymentRole(EXTERNAL_ID);

        assertThat(role).isEqualTo("premium_year");
    }

    @Test
    @DisplayName("getPaymentRole: Cache hit (NONE marker) -> returns null without DB call")
    void getPaymentRole_cacheHitNone_returnsNull() {
        template.opsForValue().set(KEY_PREFIX + EXTERNAL_ID, "NONE");

        String role = entitlementCache.getPaymentRole(EXTERNAL_ID);

        assertThat(role).isNull();
    }

    @Test
    @DisplayName("evict: removes key from Redis")
    void evict_removesKeyFromRedis() {
        template.opsForValue().set(KEY_PREFIX + EXTERNAL_ID, PLAN_CODE);

        entitlementCache.evict(EXTERNAL_ID);

        Boolean hasKey = template.hasKey(KEY_PREFIX + EXTERNAL_ID);
        assertThat(hasKey).isFalse();
    }

    @Test
    @DisplayName("setPaymentRole: sets role in Redis")
    void setPaymentRole_setsRoleInRedis() {
        entitlementCache.setPaymentRole(EXTERNAL_ID, "basic_month");

        String cached = template.opsForValue().get(KEY_PREFIX + EXTERNAL_ID);
        assertThat(cached).isEqualTo("basic_month");
    }
}