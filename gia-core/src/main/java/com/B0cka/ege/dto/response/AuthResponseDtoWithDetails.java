package com.B0cka.ege.dto.response;

import lombok.*;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponseDtoWithDetails {

    private String accessToken;
    private String refreshToken;
    private String userId;
    private String username;
    private String password;
    private List<String> roles;

}
