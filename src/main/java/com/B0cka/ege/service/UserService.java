package com.B0cka.ege.service;

import com.B0cka.ege.dto.AuthResponseDto;
import com.B0cka.ege.dto.AuthResponseDtoWIthDet;
import com.B0cka.ege.dto.ConUserDto;
import com.B0cka.ege.dto.UpdateProfileDto;

public interface UserService {

    AuthResponseDtoWIthDet registerGuest();

    AuthResponseDto updateProfile(UpdateProfileDto dto);

    Void createConUser(ConUserDto conUserDto);
}
