package com.B0cka.ege.dto;

import lombok.*;

@Data
@Builder
public class AuthResponseDtoWIthDet extends AuthResponseDto{

    private String accessToken;
    private String refreshToken;
    private String userId;
    private String username;
    private String password;
    private String BEARER_TOKEN;
}
