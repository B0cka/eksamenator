package com.B0cka.ege.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.time.DurationMax;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.time.Duration;

@ConfigurationProperties(prefix = "payment")
@Validated
public record PaymentIntegrationProperties(
        @Valid Service service,
        @Valid Callback callback
) {
    public record Service(
            @NotNull URI url,
            @NotBlank @Size(min = 32) String token,
            @NotNull @DurationMin(millis = 100) Duration connectTimeout,
            @NotNull @DurationMin(seconds = 1) Duration readTimeout
    ) {}

    public record Callback(
            @NotBlank @Size(min = 32) String secret,
            @NotNull
            @DurationMin(seconds = 30)
            @DurationMax(minutes = 15)
            Duration maxAge
    ) {}

    @AssertTrue(message = "payment internal token and callback secret must differ")
    public boolean hasDistinctCredentials() {
        return service == null || callback == null
                || !service.token().equals(callback.secret());
    }
}


