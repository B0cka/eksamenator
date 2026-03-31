package com.B0cka.ege.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponseDto {
    private String userId;
    private String username;
    private String password;
    private String BEARER_TOKEN;

    public AuthResponseDto(String userId, String username,  String BEARER_TOKEN) {
        this.username = username;
        this.userId = userId;
        this.BEARER_TOKEN = BEARER_TOKEN;
    }
}