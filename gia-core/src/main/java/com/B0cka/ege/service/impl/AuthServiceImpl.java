package com.B0cka.ege.service.impl;

import com.B0cka.ege.component.CredentialGenerator;
import com.B0cka.ege.component.EmailVerify;
import com.B0cka.ege.component.security.JwtService;
import com.B0cka.ege.component.security.RefreshTokenService;
import com.B0cka.ege.dto.AuthResponseDto;
import com.B0cka.ege.dto.AuthResponseDtoWIthDet;
import com.B0cka.ege.dto.ConUserDto;
import com.B0cka.ege.dto.EmailRequest;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.repository.UserRepository;
import com.B0cka.ege.service.AuthService;
import com.B0cka.ege.service.MailService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final EmailVerify emailVerify;
    private final MailService mailService;

    @Value("${email.path}")
    private String SITE_PATH;

    @Override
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

        return buildAuthResponse(user, rawPassword);
    }

    @Override
    public AuthResponseDtoWIthDet createConUser(ConUserDto dto) {

        UserEntity user = getCurrentUser();

        user.setEmail(dto.getEmail());
        user.setPasswordHash(passwordEncoder.encode(dto.getPassword()));

        String token = UUID.randomUUID().toString();
        emailVerify.saveToken(token, user.getExternalId());

        String link = SITE_PATH + "/verify?token=" + token;

        mailService.sendEmail(
                new EmailRequest(dto.getEmail(), "VERIFY", link)
        );

        userRepository.save(user);

        return buildAuthResponse(user, null);
    }

    @Override
    public AuthResponseDtoWIthDet verifyEmail(String token) {

        String userId = emailVerify.getUserId(token);

        if (userId == null) {
            throw new RuntimeException("Invalid or expired token");
        }

        UserEntity user = userRepository.findByExternalId(userId).orElseThrow();

        if (!user.getRoles().contains("ROLE_CONUSER")) {
            List<String> roles = new ArrayList<>(user.getRoles());
            roles.add("ROLE_CONUSER");
            user.setRoles(roles);
            user.setEnabled(true);
            userRepository.save(user);
        }

        emailVerify.deleteToken(token);

        return buildAuthResponse(user, null);
    }

    @Override
    public AuthResponseDto refresh(String refreshToken) {

        String userId = refreshTokenService.validateRefreshToken(refreshToken);

        if (userId == null) {
            throw new RuntimeException("Invalid refresh token");
        }

        UserEntity user = userRepository.findByExternalId(userId).orElseThrow();

        String newAccess = jwtService.generateToken(user.getExternalId(), user.getRoles());

        return new AuthResponseDto(
                user.getExternalId(),
                user.getUsername(),
                newAccess
        );
    }

    @Override
    public void logout(String refreshToken) {
        if (refreshToken != null) {
            refreshTokenService.deleteRefreshToken(refreshToken);
        }
    }

    private UserEntity getCurrentUser() {
        String userId = (String) SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getPrincipal();

        return userRepository.findByExternalId(userId).orElseThrow();
    }

    private AuthResponseDtoWIthDet buildAuthResponse(UserEntity user, String rawPassword) {

        String access = jwtService.generateToken(user.getExternalId(), user.getRoles());
        String refresh = refreshTokenService.createRefreshToken(user.getExternalId());

        return AuthResponseDtoWIthDet.builder()
                .userId(user.getExternalId())
                .accessToken(access)
                .refreshToken(refresh)
                .username(user.getUsername())
                .password(rawPassword)
                .build();
    }
}