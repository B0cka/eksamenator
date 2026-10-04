package com.B0cka.ege.dto.request.payment;

import com.fasterxml.jackson.annotation.JsonProperty;

public record CreatePaymentRequest(
        @JsonProperty("uid") String uid,
        @JsonProperty("plan_id") long planId
) {}