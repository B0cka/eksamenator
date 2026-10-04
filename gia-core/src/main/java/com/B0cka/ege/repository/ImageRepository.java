package com.B0cka.ege.repository;

import com.B0cka.common.dto.FipiImageKind;
import com.B0cka.ege.entity.ImageEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ImageRepository extends JpaRepository<ImageEntity, Long> {

    Page<ImageEntity> findByKind(FipiImageKind kind, Pageable pageable);
}