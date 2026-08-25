package com.B0cka.ege.service.impl;

import com.B0cka.common.dto.EmailRequest;
import com.B0cka.ege.aspect.TrackEvent;
import com.B0cka.ege.component.cache.EntitlementCache;
import com.B0cka.ege.component.security.CredentialGenerator;
import com.B0cka.ege.component.security.EmailVerify;
import com.B0cka.ege.component.security.JwtService;
import com.B0cka.ege.component.security.RefreshTokenService;
import com.B0cka.ege.dto.request.user.ConUserDto;
import com.B0cka.ege.dto.request.user.LoginRequestDto;
import com.B0cka.ege.dto.response.AuthResponseDtoWithDetails;
import com.B0cka.ege.entity.VkUserInfo;
import com.B0cka.ege.enums.AuthProvider;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.enums.AppEventType;
import com.B0cka.ege.ex.ExistEmailException;
import com.B0cka.ege.ex.UnauthorizedException;
import com.B0cka.ege.repository.UserRepository;
import com.B0cka.ege.service.AuthService;
import com.B0cka.ege.service.MailService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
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
    private final EntitlementCache entitlementCache;

    @Value("${site.path}")
    private String SITE_PATH;

    @Value("${frontend.site.path}")
    private String FRONTEND_PATH;

    @TrackEvent(AppEventType.AUTH_GUEST_REGISTER)
    @Override
    public AuthResponseDtoWithDetails registerGuest() {

        String uuid = UUID.randomUUID().toString();
        String rawPassword = CredentialGenerator.generatePassword(8);
        String username = CredentialGenerator.generateUsername();

        UserEntity user = UserEntity.builder()
                .externalId(uuid)
                .username(username)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .roles(List.of("ROLE_USER"))
                .oauthId(null)
                .authProvider(AuthProvider.LOCAL)
                .build();

        userRepository.save(user);

        return buildAuthResponse(user, null);
    }

    @TrackEvent(AppEventType.AUTH_CONSCIOUS_REGISTER)
    @Override
    public AuthResponseDtoWithDetails createConUser(ConUserDto dto) {

        if (userRepository.existsByEmail(dto.getEmail())) {
            throw new ExistEmailException(
                    "Аккаунт с почтой " + dto.getEmail() + " уже существует!"
            );
        }

        UserEntity user = getCurrentUser();

        user.setEmail(dto.getEmail());
        user.setPasswordHash(passwordEncoder.encode(dto.getPassword()));
        user.setUsername(dto.getLogin());
        user.setAuthProvider(AuthProvider.LOCAL);
        user.setOauthId(null);

        String token = UUID.randomUUID().toString();
        emailVerify.saveToken(token, user.getExternalId());

        String link = SITE_PATH + FRONTEND_PATH + token;

        mailService.sendEmail(
                new EmailRequest(dto.getEmail(), "VERIFY", link)
        );

        userRepository.save(user);

        return buildAuthResponse(user, null);
    }


    @Override
    public AuthResponseDtoWithDetails verifyEmail(String token) {

        String userId = emailVerify.getUserId(token);

        if (userId == null) {
            throw new UnauthorizedException("Invalid or expired token");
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

    @TrackEvent(AppEventType.AUTH_REFRESH)
    @Override
    public AuthResponseDtoWithDetails refresh(String refreshToken) {

        String userId = refreshTokenService.validateRefreshToken(refreshToken);

        if (userId == null) {
            throw new UnauthorizedException("Invalid refresh token");
        }

        UserEntity user = userRepository.findByExternalId(userId)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        refreshTokenService.deleteRefreshToken(refreshToken);
        String newRefresh = refreshTokenService.createRefreshToken(userId);

        List<String> roles = new ArrayList<>(user.getRoles());

        String paymentRole = entitlementCache.getPaymentRole(user.getExternalId());
        if (paymentRole != null) {
            if (!roles.contains(paymentRole)) {
                roles.add(paymentRole);
                log.debug("Added payment role {} to JWT for user {}", paymentRole, user.getExternalId());
            }
        }

        String newAccess = jwtService.generateToken(user.getExternalId(), user.getRoles());

        return AuthResponseDtoWithDetails.builder()
                .userId(user.getExternalId())
                .username(user.getUsername())
                .roles(roles)
                .accessToken(newAccess)
                .refreshToken(newRefresh)
                .build();
    }

    @Override
    public void logout(String refreshToken) {
        if (refreshToken != null) {
            refreshTokenService.deleteRefreshToken(refreshToken);
        }
    }

    @TrackEvent(AppEventType.AUTH_LOGIN)
    @Override
    public AuthResponseDtoWithDetails authoriseUser(LoginRequestDto dto) {
        UserEntity user;

        if (dto.getIdentifier().contains("@")) {

            user = userRepository.findByEmailAndAuthProvider(
                    dto.getIdentifier(),
                    AuthProvider.LOCAL
            ).orElseThrow(() -> new UnauthorizedException("Неверные учетные данные"));

            if (!user.isEnabled()) {
                throw new UnauthorizedException("Неверные учетные данные");
            }
        } else {
            user = userRepository.findByUsername(dto.getIdentifier())
                    .orElseThrow(() -> new UnauthorizedException("Неверные учетные данные"));
        }

        if (user.getAuthProvider() != AuthProvider.LOCAL) {
            throw new UnauthorizedException(
                    "Этот аккаунт зарегистрирован через " + user.getAuthProvider() + ". Используйте соответствующую кнопку входа."
            );
        }

        if (!passwordEncoder.matches(dto.getPassword(), user.getPasswordHash())) {
            throw new UnauthorizedException("Неверные учетные данные");
        }

        return buildAuthResponse(user, null);
    }

    public AuthResponseDtoWithDetails loginOrRegisterOAuth(
            String oauthId,
            String email,
            String firstName,
            String lastName,
            AuthProvider provider) {


        Optional<UserEntity> byOauth =
                userRepository.findByOauthIdAndAuthProvider(oauthId, provider);

        if (byOauth.isPresent()) {
            UserEntity user = byOauth.get();

            if (email != null && !email.equals(user.getEmail())) {

                if (!userRepository.existsByEmail(email)) {
                    user.setEmail(email);
                    userRepository.save(user);
                } else {
                    log.warn("{} user {} tried to update email to {}, but it's taken",
                            provider, oauthId, email);
                }
            }
            log.info("{} login: existing user oauthId={}", provider, oauthId);
            return buildAuthResponse(user, null);
        }

        if (email != null && !email.isBlank()) {
            if (userRepository.existsByEmail(email)) {
                throw new ExistEmailException(
                        "Аккаунт с почтой " + email + " уже существует. " +
                                "Войдите через существующий аккаунт."
                );
            }
        }

        String uuid = UUID.randomUUID().toString();
        String username = buildUsername(firstName, lastName);

        UserEntity newUser = UserEntity.builder()
                .externalId(uuid)
                .oauthId(oauthId)
                .username(username)
                .email(email)
                .passwordHash(null)
                .authProvider(provider)
                .roles(List.of("ROLE_USER", "ROLE_CONUSER"))
                .enabled(true)
                .build();

        userRepository.save(newUser);
        log.info("Created new {} user: oauthId={}, email={}", provider.name(), oauthId, email);

        return buildAuthResponse(newUser, null);
    }

    @TrackEvent(AppEventType.AUTH_OAUTH_LOGIN)
    public AuthResponseDtoWithDetails loginOrRegisterVkUser(VkUserInfo vkUser) {
        return loginOrRegisterOAuth(
                vkUser.getUserId(),
                vkUser.getEmail(),
                vkUser.getFirstName(),
                vkUser.getLastName(),
                AuthProvider.VK
        );
    }

    private String buildUsername(String firstName, String lastName) {
        String name = (firstName != null ? firstName : "") + " " + (lastName != null ? lastName : "");
        name = name.trim();
        return name.isBlank() ? CredentialGenerator.generateUsername() : name;
    }

    private UserEntity getCurrentUser() {
        String userId = (String) SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getPrincipal();

        return userRepository.findByExternalId(userId).orElseThrow();
    }

    private AuthResponseDtoWithDetails buildAuthResponse(UserEntity user, String rawPassword) {

        List<String> roles = new ArrayList<>(user.getRoles());
        String paymentRole = entitlementCache.getPaymentRole(user.getExternalId());

        if (paymentRole != null && !roles.contains(paymentRole)) {
            roles.add(paymentRole);
        }

        String refresh = refreshTokenService.createRefreshToken(user.getExternalId());
        String access = jwtService.generateToken(user.getExternalId(), roles);

        return AuthResponseDtoWithDetails.builder()
                .userId(user.getExternalId())
                .accessToken(access)
                .roles(roles)
                .refreshToken(refresh)
                .username(user.getUsername())
                .password(rawPassword)
                .build();
    }
}