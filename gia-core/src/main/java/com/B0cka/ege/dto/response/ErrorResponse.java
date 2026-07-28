package com.B0cka.ege.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

public record ErrorResponse(
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        LocalDateTime timestamp,
        int status,
        String error,
        String message,
        String path
) {}