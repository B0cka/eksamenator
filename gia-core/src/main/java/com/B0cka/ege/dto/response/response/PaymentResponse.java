package com.B0cka.ege.dto.response.response;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.net.URI;
import java.util.UUID;

public record PaymentResponse(
        UUID id,
        String status,
        @JsonProperty("confirmation_url") URI confirmationUrl
) {}
