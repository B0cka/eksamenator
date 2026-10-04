package com.B0cka.ege.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

@Data
@Configuration
@ConfigurationProperties(prefix = "fipi")
public class FipiProjectsProperties {

    private Map<String, ProjectConfig> projects = new HashMap<>();

    @Data
    public static class ProjectConfig {
        /** URL проекта на ege.fipi.ru */
        private String projectUrl;
        /** URL парсера для этого предмета */
        private String parserLink;
    }
}