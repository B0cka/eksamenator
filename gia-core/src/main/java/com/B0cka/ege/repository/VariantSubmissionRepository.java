package com.B0cka.ege.repository;

import com.B0cka.ege.entity.VariantSubmissionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VariantSubmissionRepository extends JpaRepository<VariantSubmissionEntity, Long> {

    List<VariantSubmissionEntity> findAllByUserId(String userId);

    Optional<VariantSubmissionEntity> findByVariantIdAndUserId(Long variantId, String userId);

}