package cache;

import com.B0cka.ege.component.cache.EntitlementCache;
import com.B0cka.ege.entity.EntitlementEntity;
import com.B0cka.ege.repository.EntitlementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("EntitlementCache — unit-тесты")
class EntitlementCacheTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private EntitlementRepository repository;

    @InjectMocks
    private EntitlementCache cache;

    private static final String EXTERNAL_ID = "user-external-id-123";
    private static final String KEY = "payment:role:" + EXTERNAL_ID;
    private static final String NONE_MARKER = "NONE";

    @BeforeEach
    void setUp() {
        cache = new EntitlementCache(redisTemplate, repository);
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    // ============================================================
    // getPaymentRole — cache hit
    // ============================================================

    @Test
    @DisplayName("cache hit с ролью — возвращает роль без обращения к БД")
    void getPaymentRole_cacheHit_withRole() {
        String cachedRole = "ROLE_SWAGA_PAYMENT";
        when(valueOperations.get(KEY)).thenReturn(cachedRole);

        String result = cache.getPaymentRole(EXTERNAL_ID);

        assertThat(result).isEqualTo(cachedRole);
        verify(valueOperations).get(KEY);
        verify(repository, never()).findByUserExternalId(anyString());
        verify(valueOperations, never()).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));
    }

    @Test
    @DisplayName("cache hit с NONE_MARKER — возвращает null без обращения к БД")
    void getPaymentRole_cacheHit_noneMarker() {
        when(valueOperations.get(KEY)).thenReturn(NONE_MARKER);

        String result = cache.getPaymentRole(EXTERNAL_ID);

        assertThat(result).isNull();
        verify(valueOperations).get(KEY);
        verify(repository, never()).findByUserExternalId(anyString());
    }

    // ============================================================
    // getPaymentRole — cache miss, запись есть в БД и валидна
    // ============================================================

    @Test
    @DisplayName("cache miss, валидная запись в БД — кэширует роль и возвращает её")
    void getPaymentRole_cacheMiss_validInDb() {
        EntitlementEntity entity = EntitlementEntity.builder()
                .userExternalId(EXTERNAL_ID)
                .planCode("pro_month")
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                .build();

        when(valueOperations.get(KEY)).thenReturn(null);
        when(repository.findByUserExternalId(EXTERNAL_ID)).thenReturn(Optional.of(entity));

        String result = cache.getPaymentRole(EXTERNAL_ID);

        // Текущая реализация игнорирует planCode и возвращает хардкод
        assertThat(result).isEqualTo("ROLE_SWAGA_PAYMENT");
        verify(valueOperations).set(eq(KEY), eq("ROLE_SWAGA_PAYMENT"), eq(2L), eq(TimeUnit.HOURS));
        verify(repository).findByUserExternalId(EXTERNAL_ID);
    }

    @Test
    @DisplayName("cache miss, валидная запись с истекающим сроком — всё равно кэширует (ещё не истекла)")
    void getPaymentRole_cacheMiss_expiringSoonStillValid() {
        EntitlementEntity entity = EntitlementEntity.builder()
                .userExternalId(EXTERNAL_ID)
                .planCode("pro_month")
                .expiresAt(Instant.now().plus(1, ChronoUnit.MINUTES))
                .build();

        when(valueOperations.get(KEY)).thenReturn(null);
        when(repository.findByUserExternalId(EXTERNAL_ID)).thenReturn(Optional.of(entity));

        String result = cache.getPaymentRole(EXTERNAL_ID);

        assertThat(result).isNotNull();
        verify(valueOperations).set(eq(KEY), anyString(), eq(2L), eq(TimeUnit.HOURS));
    }

    // ============================================================
    // getPaymentRole — cache miss, запись просрочена
    // ============================================================

    @Test
    @DisplayName("cache miss, запись в БД просрочена — кэширует NONE_MARKER и возвращает null")
    void getPaymentRole_cacheMiss_expiredInDb() {
        EntitlementEntity entity = EntitlementEntity.builder()
                .userExternalId(EXTERNAL_ID)
                .planCode("pro_month")
                .expiresAt(Instant.now().minus(1, ChronoUnit.DAYS))
                .build();

        when(valueOperations.get(KEY)).thenReturn(null);
        when(repository.findByUserExternalId(EXTERNAL_ID)).thenReturn(Optional.of(entity));

        String result = cache.getPaymentRole(EXTERNAL_ID);

        assertThat(result).isNull();
        verify(valueOperations).set(eq(KEY), eq(NONE_MARKER), eq(2L), eq(TimeUnit.HOURS));
    }

    @Test
    @DisplayName("cache miss, запись истекла ровно только что — кэширует NONE_MARKER")
    void getPaymentRole_cacheMiss_justExpired() {
        EntitlementEntity entity = EntitlementEntity.builder()
                .userExternalId(EXTERNAL_ID)
                .planCode("pro_month")
                .expiresAt(Instant.now().minus(1, ChronoUnit.SECONDS))
                .build();

        when(valueOperations.get(KEY)).thenReturn(null);
        when(repository.findByUserExternalId(EXTERNAL_ID)).thenReturn(Optional.of(entity));

        String result = cache.getPaymentRole(EXTERNAL_ID);

        assertThat(result).isNull();
        verify(valueOperations).set(eq(KEY), eq(NONE_MARKER), eq(2L), eq(TimeUnit.HOURS));
    }

    // ============================================================
    // getPaymentRole — cache miss, записи нет в БД
    // ============================================================

    @Test
    @DisplayName("cache miss, записи нет в БД — кэширует NONE_MARKER и возвращает null")
    void getPaymentRole_cacheMiss_notInDb() {
        when(valueOperations.get(KEY)).thenReturn(null);
        when(repository.findByUserExternalId(EXTERNAL_ID)).thenReturn(Optional.empty());

        String result = cache.getPaymentRole(EXTERNAL_ID);

        assertThat(result).isNull();
        verify(valueOperations).set(eq(KEY), eq(NONE_MARKER), eq(2L), eq(TimeUnit.HOURS));
    }

    // ============================================================
    // TTL проверки
    // ============================================================

    @Test
    @DisplayName("при кэшировании роли используется TTL = 2 часа")
    void getPaymentRole_cacheMiss_validInDb_usesCorrectTtl() {
        EntitlementEntity entity = EntitlementEntity.builder()
                .userExternalId(EXTERNAL_ID)
                .expiresAt(Instant.now().plus(30, ChronoUnit.DAYS))
                .build();

        when(valueOperations.get(KEY)).thenReturn(null);
        when(repository.findByUserExternalId(EXTERNAL_ID)).thenReturn(Optional.of(entity));

        cache.getPaymentRole(EXTERNAL_ID);

        verify(valueOperations).set(eq(KEY), anyString(), eq(2L), eq(TimeUnit.HOURS));
    }

    @Test
    @DisplayName("при кэшировании NONE_MARKER используется TTL = 2 часа")
    void getPaymentRole_cacheMiss_notInDb_usesCorrectTtl() {
        when(valueOperations.get(KEY)).thenReturn(null);
        when(repository.findByUserExternalId(EXTERNAL_ID)).thenReturn(Optional.empty());

        cache.getPaymentRole(EXTERNAL_ID);

        verify(valueOperations).set(eq(KEY), eq(NONE_MARKER), eq(2L), eq(TimeUnit.HOURS));
    }

    // ============================================================
    // evict
    // ============================================================

    @Test
    @DisplayName("evict — удаляет ключ из Redis")
    void evict_deletesKeyFromRedis() {
        when(redisTemplate.delete(KEY)).thenReturn(true);

        cache.evict(EXTERNAL_ID);

        verify(redisTemplate).delete(KEY);
    }

    @Test
    @DisplayName("evict — работает даже если ключа нет в Redis")
    void evict_worksWhenKeyDoesNotExist() {
        when(redisTemplate.delete(KEY)).thenReturn(false);

        cache.evict(EXTERNAL_ID);

        verify(redisTemplate).delete(KEY);
    }

    // ============================================================
    // setPaymentRole
    // ============================================================

    @Test
    @DisplayName("setPaymentRole — сохраняет роль в Redis с TTL 2 часа")
    void setPaymentRole_savesRoleWithTtl() {
        String role = "ROLE_SWAGA_PAYMENT";

        cache.setPaymentRole(EXTERNAL_ID, role);

        verify(valueOperations).set(eq(KEY), eq(role), eq(2L), eq(TimeUnit.HOURS));
    }

    @Test
    @DisplayName("setPaymentRole — корректно строит ключ с префиксом")
    void setPaymentRole_usesCorrectKeyPrefix() {
        String customId = "some-other-user-456";
        String expectedKey = "payment:role:" + customId;

        cache.setPaymentRole(customId, "ROLE_SWAGA_PAYMENT");

        verify(valueOperations).set(eq(expectedKey), eq("ROLE_SWAGA_PAYMENT"), eq(2L), eq(TimeUnit.HOURS));
    }

    // ============================================================
    // Ключ — проверка buildKey (через публичные методы)
    // ============================================================

    @Test
    @DisplayName("buildKey — разные externalId дают разные ключи")
    void buildKey_differentIdsProduceDifferentKeys() {
        when(valueOperations.get("payment:role:user-A")).thenReturn("ROLE_A");
        when(valueOperations.get("payment:role:user-B")).thenReturn("ROLE_B");

        String resultA = cache.getPaymentRole("user-A");
        String resultB = cache.getPaymentRole("user-B");

        assertThat(resultA).isEqualTo("ROLE_A");
        assertThat(resultB).isEqualTo("ROLE_B");
        verify(valueOperations).get("payment:role:user-A");
        verify(valueOperations).get("payment:role:user-B");
    }
}