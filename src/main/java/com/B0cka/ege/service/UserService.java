package com.B0cka.ege.service;

import com.B0cka.ege.dto.AuthResponseDto;
import com.B0cka.ege.dto.UpdateProfileDto;

public interface UserService {

    AuthResponseDto registerGuest();

    AuthResponseDto updateProfile(String userId, UpdateProfileDto dto);

}
