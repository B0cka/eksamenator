package com.B0cka.ege.repository;

import com.B0cka.ege.entity.VariantAnswerEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VariantAnswerRepository extends JpaRepository<VariantAnswerEntity, Long> {

    List<VariantAnswerEntity> findAllBySubmissionId(Long submissionId);
}