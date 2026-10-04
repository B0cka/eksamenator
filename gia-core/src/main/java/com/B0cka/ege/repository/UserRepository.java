package com.B0cka.ege.repository;

import com.B0cka.ege.enums.AuthProvider;
import com.B0cka.ege.entity.UserEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<UserEntity, Long> {
    Optional<UserEntity> findByExternalId(String externalId);
    Optional<UserEntity> findByUsername(String username);

    Optional<UserEntity> findByEmailAndAuthProvider(String email, AuthProvider provider);

    Optional<UserEntity> findByOauthIdAndAuthProvider(String oauthId, AuthProvider provider);

    boolean existsByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM UserEntity u WHERE u.externalId = :externalId")
    Optional<UserEntity> findByExternalIdForUpdate(@Param("externalId") String externalId);

}