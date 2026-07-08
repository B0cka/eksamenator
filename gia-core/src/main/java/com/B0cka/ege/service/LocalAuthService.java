package com.B0cka.ege.service;

import com.B0cka.ege.dto.response.AuthResponseDtoWithDetails;
import com.B0cka.ege.dto.request.user.ConUserDto;
import com.B0cka.ege.dto.request.user.LoginRequestDto;

public interface LocalAuthService {

    AuthResponseDtoWithDetails registerGuest();

    AuthResponseDtoWithDetails createConUser(ConUserDto dto);

    AuthResponseDtoWithDetails verifyEmail(String token);

    AuthResponseDtoWithDetails refresh(String refreshToken);

    void logout(String refreshToken);

    AuthResponseDtoWithDetails authoriseUser(LoginRequestDto dto);


}