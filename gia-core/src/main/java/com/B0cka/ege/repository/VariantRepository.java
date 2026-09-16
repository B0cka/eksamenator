package com.B0cka.ege.repository;

import com.B0cka.ege.entity.VariantEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface VariantRepository extends JpaRepository<VariantEntity, Long> {

    @Query("""
        SELECT DISTINCT v FROM VariantEntity v
        LEFT JOIN FETCH v.taskEntities t
        LEFT JOIN FETCH t.images
        WHERE v.id = :id
    """)
    Optional<VariantEntity> findByIdWithTasks(@Param("id") Long id);
}