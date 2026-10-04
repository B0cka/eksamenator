package com.B0cka;

import com.B0cka.solver.config.AiClientProperties;
import com.B0cka.solver.config.BatchProperties;
import com.B0cka.solver.config.FipiClientProperties;
import com.B0cka.solver.config.OllamaVisionProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({AiClientProperties.class, BatchProperties.class, FipiClientProperties.class,  OllamaVisionProperties.class})
public class SolverApplication {
    public static void main(String[] args) {
        SpringApplication.run(SolverApplication.class, args);
    }
}