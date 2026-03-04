package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.CredentialGenerator;
import com.B0cka.ege.component.security.JwtService;
import com.B0cka.ege.component.security.RefreshTokenService;
import com.B0cka.ege.dto.AuthResponseDtoWIthDet;
import com.B0cka.ege.dto.ConUserDto;
import com.B0cka.ege.service.UserService;
import com.B0cka.ege.dto.AuthResponseDto;
import com.B0cka.ege.dto.UpdateProfileDto;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.ex.NotFoundExceprion;
import com.B0cka.ege.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    @Override
    @Transactional
    public AuthResponseDtoWIthDet registerGuest() {

        String uuid = UUID.randomUUID().toString();
        String rawPassword = CredentialGenerator.generatePassword(8);
        String username = CredentialGenerator.generateUsername();

        UserEntity user = UserEntity.builder()
                .externalId(uuid)
                .username(username)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .roles(List.of("ROLE_USER"))
                .build();

        userRepository.save(user);
        return AuthResponseDtoWIthDet.builder()
                .userId(uuid)
                .accessToken(jwtService.generateToken(user.getExternalId(), user.getRoles()))
                .refreshToken(refreshTokenService.createRefreshToken(user.getExternalId()))
                .username(username)
                .password(rawPassword)
                .build();
    }

    @Override
    @Transactional
    public AuthResponseDto updateProfile(UpdateProfileDto dto) {

        String userId = (String) SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getPrincipal();

        UserEntity user = userRepository.findByExternalId(userId)
                .orElseThrow(() -> new NotFoundExceprion("User not found"));

        if (dto.getUsername() != null && !dto.getUsername().isBlank()) {
            user.setUsername(dto.getUsername());
        }

        if (dto.getPassword() != null && !dto.getPassword().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(dto.getPassword()));
        }

        return AuthResponseDto.builder()
                .userId(user.getExternalId())
                .username(user.getUsername())
                .build();
    }

    @Override
    public Void createConUser(ConUserDto conUserDto) {
        String userId = (String) SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getPrincipal();

        UserEntity user = userRepository.findByExternalId(userId).orElseThrow();

        user.setEmail(conUserDto.getEmail());
        List<String > roles = new ArrayList<>(user.getRoles());
        roles.add("ROLE_CONUSER");
        user.setRoles(roles);

        user.setPasswordHash(passwordEncoder.encode(conUserDto.getPassword()));


    }

}