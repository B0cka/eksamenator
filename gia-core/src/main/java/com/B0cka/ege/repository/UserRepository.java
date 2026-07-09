package com.B0cka.ege.repository;

import com.B0cka.ege.entity.AuthProvider;
import com.B0cka.ege.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<UserEntity, Long> {
    Optional<UserEntity> findByExternalId(String externalId);
    Optional<UserEntity> findByUsername(String username);

    Optional<UserEntity> findByEmailAndAuthProvider(String email, AuthProvider provider);

    Optional<UserEntity> findByOauthIdAndAuthProvider(String oauthId, AuthProvider provider);

    boolean existsByEmail(String email);

}