package com.B0cka.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Map;

@Data
@Component
@ConfigurationProperties(prefix = "fipi.parser")
public class FipiParserProperties {
    private String baseUrl;
    private Map<String, String> links;
}