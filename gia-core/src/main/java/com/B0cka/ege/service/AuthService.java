package com.B0cka.ege.service;

import com.B0cka.ege.dto.AuthResponseDtoWIthDet;
import com.B0cka.ege.dto.ConUserDto;

public interface AuthService {

    AuthResponseDtoWIthDet registerGuest();

    AuthResponseDtoWIthDet createConUser(ConUserDto dto);

    AuthResponseDtoWIthDet verifyEmail(String token);

    AuthResponseDtoWIthDet refresh(String refreshToken);

    void logout(String refreshToken);

    AuthResponseDtoWIthDet authoriseUser(ConUserDto conUserDto);
}