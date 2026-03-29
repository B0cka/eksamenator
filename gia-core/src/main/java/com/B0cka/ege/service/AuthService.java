package com.B0cka.ege.service;

import com.B0cka.ege.dto.AuthResponseDtoWithDetails;
import com.B0cka.ege.dto.ConUserDto;
import com.B0cka.ege.dto.LoginRequestDto;

public interface AuthService {

    AuthResponseDtoWithDetails registerGuest();

    AuthResponseDtoWithDetails createConUser(ConUserDto dto);

    AuthResponseDtoWithDetails verifyEmail(String token);

    AuthResponseDtoWithDetails refresh(String refreshToken);

    void logout(String refreshToken);

    AuthResponseDtoWithDetails authoriseUser(LoginRequestDto dto);
}