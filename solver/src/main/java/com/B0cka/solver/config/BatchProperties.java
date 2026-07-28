package com.B0cka.solver.config;

import jakarta.validation.constraints.*;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Data
@Validated
@ConfigurationProperties(prefix = "solver.batch")
public class BatchProperties {
    @Positive private long maxContextTokens = 65_536;
    @DecimalMin("0.1") @DecimalMax("0.9")
    private double inputTokensRatio = 0.5;
    @DecimalMin("1.0")
    private double charsPerToken = 2.5;

    @Positive private int promptOverheadTokens = 3000;
    @Positive private int maxTasksPerBatch = 5;
}