package com.B0cka.solver.entity;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "solver.ai")
@Data
public class AiClientProperties {

    private String provider = "cerebras";
    private String defaultModel = "gpt-oss-120b";

    // API конфиг
    private String baseUrl = "https://api.cerebras.ai/v1";
    private String apiKey = "";

    // Таймауты
    private int connectionTimeoutSec = 10;
    private int readTimeoutSec = 60;
    private int writeTimeoutSec = 30;

    // Retry логика
    private int maxRetries = 3;
    private int initialDelaySec = 2;
    private double backoffMultiplier = 2.0;
    private int maxDelaySec = 60;

    // Лимиты и фолбэки
    private boolean fallbackOnError = true;

}
