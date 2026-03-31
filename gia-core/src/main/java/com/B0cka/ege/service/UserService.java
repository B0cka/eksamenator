package com.B0cka.ege.service;

import com.B0cka.ege.dto.response.AuthResponseDto;
import com.B0cka.ege.dto.request.user.UpdateProfileDto;
import com.B0cka.ege.entity.UserEntity;

public interface UserService {

    AuthResponseDto updateProfile(UpdateProfileDto dto);

    UserEntity getCurrentUser();
}