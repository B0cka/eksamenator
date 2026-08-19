package com.B0cka.ege.dto.request.payment;

import jakarta.validation.constraints.Positive;

public record PublicCreatePaymentRequest(@Positive long planId) {}