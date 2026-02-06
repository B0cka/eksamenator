package com.B0cka.ege.repository;

import com.B0cka.ege.entity.SolvedTaskEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Set;

@Repository
public interface SolvedTaskRepository extends JpaRepository<SolvedTaskEntity, Long> {

    @Query("SELECT s.taskId FROM SolvedTaskEntity s WHERE s.userId = :userId")
    Set<Long> findTaskIdsByUserId(@Param("userId") String userId);
}