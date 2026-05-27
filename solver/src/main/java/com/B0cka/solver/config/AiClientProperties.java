package com.B0cka.solver.config;


import jakarta.validation.constraints.*;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Data
@Validated
@ConfigurationProperties(prefix = "solver.ai")
public class AiClientProperties {
    @NotBlank private String provider = "qwen-free";
    @NotBlank private String model = "qwen3-235b-a22b";
    @NotBlank private String baseUrl;
    @NotBlank private String apiKey;

    @Positive private int connectionTimeoutSec = 10;
    @Positive private int readTimeoutSec = 60;
    @Positive private int writeTimeoutSec = 30;

    @Min(0) private int maxRetries = 3;
    @Positive private long initialDelayMs = 2000;
    @DecimalMin("1.0") private double backoffMultiplier = 2.0;
    @Positive private long maxDelayMs = 60_000;

    private boolean fallbackOnError = true;

    @DecimalMin("0.0") @DecimalMax("2.0")
    private double temperature = 0.1;

    @Positive private int maxOutputTokens = 8192;
}