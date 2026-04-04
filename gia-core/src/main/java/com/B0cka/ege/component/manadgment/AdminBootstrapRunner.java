package com.B0cka.ege.component.manadgment;

import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class AdminBootstrapRunner implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${bootstrap.god-mode.enabled:true}")
    private boolean enabled;

    @Value("${bootstrap.god-mode.email:}")
    private String email;

    @Value("${bootstrap.god-mode.username:}")
    private String username;

    @Value("${bootstrap.god-mode.password:}")
    private String password;

    @Override
    public void run(String... args) {
        if (!enabled) {
            log.info("Bootstrap GOD_MODE user disabled");
            return;
        }

        if (email.isBlank() || username.isBlank() || password.isBlank()) {
            log.warn("Bootstrap GOD_MODE user skipped: email/username/password not configured");
            return;
        }

        if (userRepository.existsByEmail(email)) {
            log.info("Bootstrap GOD_MODE user already exists: {}", email);
            return;
        }

        UserEntity user = UserEntity.builder()
                .externalId(java.util.UUID.randomUUID().toString())
                .email(email)
                .username(username)
                .passwordHash(passwordEncoder.encode(password))
                .enabled(true)
                .roles(List.of("ROLE_USER", "ROLE_CONUSER", "ROLE_GOD_MODE"))
                .build();

        userRepository.save(user);

        log.info("Bootstrap GOD_MODE user created: {}", email);
    }
}