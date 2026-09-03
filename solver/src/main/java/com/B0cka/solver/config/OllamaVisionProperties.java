package com.B0cka.solver.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Data
@Validated
@ConfigurationProperties(prefix = "solver.ollama")
public class OllamaVisionProperties {

    @NotBlank
    private String baseUrl = "http://localhost:11434";

    @NotBlank
    private String model = "qwen2.5vl:3b";

    @Positive
    private int connectTimeoutSec = 10;

    @Positive
    private int readTimeoutSec = 120;

    /** Промпт для расшифровки формулы */
    private String transcribePrompt =
            "Переведи математическую формулу с изображения в формат LaTeX. " +
                    "Выведи ТОЛЬКО LaTeX-код формулы, без пояснений, без markdown-обёрток, " +
                    "без ``` и без лишнего текста. Если формул несколько — выведи их через пробел.";

    @Positive
    private int maxRetries = 2;

    @Positive
    private long retryDelayMs = 2000;
}