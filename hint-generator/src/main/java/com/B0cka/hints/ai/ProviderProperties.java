package com.B0cka.hints.ai;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/** Настройки одной роли (solver или critic). Проверяются в {@link HintsAiProperties#validate()}. */
@Data
public class ProviderProperties {

    /** Для логов: чей это эндпоинт. */
    private String provider;

    /** Вместе с /v1, если он нужен провайдеру. */
    private String baseUrl;
    private String endpoint = "/chat/completions";

    private String apiKey;
    private String model;

    /** У reasoning-моделей в лимит входят и рассуждения — ставь с запасом. */
    private int maxTokens = 4096;

    /** Имя поля лимита в запросе: новые модели OpenAI принимают только max_completion_tokens. */
    private String maxTokensParam = "max_tokens";

    /** null — не отправляется (часть reasoning-моделей её не принимает). */
    private Double temperature;

    /** Дополнительные поля тела запроса, специфичные для провайдера. */
    private Map<String, Object> extraBody = new LinkedHashMap<>();

    private int connectTimeoutSec = 30;
    private int readTimeoutSec = 300;

    private int maxRetries = 3;
    private long retryDelayMs = 2000;
    // Optional, per million tokens. No guessed defaults; unconfigured costs remain unknown.
    private java.math.BigDecimal inputPricePerMillion;
    private java.math.BigDecimal cachedInputPricePerMillion;
    private java.math.BigDecimal outputPricePerMillion;
    private String currency;
    private String priceVersion;
}
