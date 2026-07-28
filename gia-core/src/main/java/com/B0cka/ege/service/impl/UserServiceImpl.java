package com.B0cka.ege.service.impl;

import com.B0cka.ege.dto.response.AuthResponseDto;
import com.B0cka.ege.dto.request.user.UpdateProfileDto;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.repository.UserRepository;
import com.B0cka.ege.service.UserService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Transactional
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public AuthResponseDto updateProfile(UpdateProfileDto dto) {

        UserEntity user = getCurrentUser();

        if (dto.getUsername() != null && !dto.getUsername().isBlank()) {
            user.setUsername(dto.getUsername());
        }

        if (dto.getPassword() != null && !dto.getPassword().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(dto.getPassword()));
        }

        return new AuthResponseDto(
                user.getExternalId(),
                user.getUsername(),
                null
        );
    }

    @Override
    public UserEntity getCurrentUser() {
        String userId = (String) SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getPrincipal();

        return userRepository.findByExternalId(userId).orElseThrow();
    }
}