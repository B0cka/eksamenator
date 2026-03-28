package com.B0cka.ege.repository;

import com.B0cka.ege.entity.SolvedTaskEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Set;

@Repository
public interface SolvedTaskRepository extends JpaRepository<SolvedTaskEntity, Long> {

    @Query("""
        select s.taskId
        from SolvedTaskEntity s
        join TaskEntity t on t.id = s.taskId
        where s.userId = :userId and t.grade = :grade
    """)
    Set<Long> findTaskIdsByUserIdAndGrade(@Param("userId") String userId,
                                          @Param("grade") Long grade);
}