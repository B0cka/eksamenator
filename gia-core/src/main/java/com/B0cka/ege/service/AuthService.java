package com.B0cka.ege.service;

import com.B0cka.ege.dto.AuthResponseDto;
import com.B0cka.ege.dto.AuthResponseDtoWIthDet;
import com.B0cka.ege.dto.ConUserDto;

public interface AuthService {

    AuthResponseDtoWIthDet registerGuest();

    AuthResponseDtoWIthDet createConUser(ConUserDto dto);

    AuthResponseDtoWIthDet verifyEmail(String token);

    AuthResponseDto refresh(String refreshToken);

    void logout(String refreshToken);
}