package com.B0cka.ege.service;

import com.B0cka.ege.dto.AuthResponseDto;
import com.B0cka.ege.dto.UpdateProfileDto;
import com.B0cka.ege.entity.UserEntity;

public interface UserService {

    AuthResponseDto updateProfile(UpdateProfileDto dto);

    UserEntity getCurrentUser();
}