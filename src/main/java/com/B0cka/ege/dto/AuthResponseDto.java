package com.B0cka.ege.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AuthResponseDto {
    private String userId;
    private String username;
    private String password;
    private String BEARER_TOKEN;
}