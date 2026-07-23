package com.B0cka.ege.analytics;

import com.B0cka.ege.repository.SolvedTaskRepository;
import com.B0cka.ege.repository.VariantAnswerRepository;
import com.B0cka.ege.repository.VariantRepository;
import db.PostgresContainerHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportTestcontainers(PostgresContainerHolder.class)
@RequiredArgsConstructor
class AnalyticsRepositoryTest {

    private SolvedTaskRepository solvedTaskRepository;
    private VariantRepository variantRepository;
    private VariantAnswerRepository variantAnswerRepository;



}