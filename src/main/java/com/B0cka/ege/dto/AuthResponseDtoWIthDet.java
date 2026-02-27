package com.B0cka.ege.dto;

import lombok.*;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponseDtoWIthDet{

    private String accessToken;
    private String refreshToken;
    private String userId;
    private String username;
    private String password;

}
