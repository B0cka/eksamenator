package com.B0cka.ege.config;

import com.B0cka.ege.enums.FlowReason;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Bean;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;

@Data
@Configuration(proxyBeanMethods = false)
@ConfigurationProperties(prefix = "flow")
public class FlowProperties {

    private int freeDailyLimit = 8;
    private ZoneId productZone = ZoneId.of("Europe/Moscow");
    private Duration repeatAvoidance = Duration.ofDays(1);
    private int minimumAttempts = 5;
    private int minimumDistinctTasks = 4;
    private double weakAccuracyThreshold = 0.60;
    private Duration reviewAfter = Duration.ofDays(7);
    private int maxConsecutiveType = 2;
    private int diversityWindow = 8;

    private List<FlowReason> reasonPreferences = List.of(
            FlowReason.NORMAL, FlowReason.WEAK, FlowReason.EXPLORE, FlowReason.REVIEW,
            FlowReason.WEAK, FlowReason.EXPLORE, FlowReason.REVIEW, FlowReason.WEAK);

    @Bean
    public Clock flowClock() {
        if (freeDailyLimit < 1 || productZone == null || repeatAvoidance == null
                || repeatAvoidance.isZero() || repeatAvoidance.isNegative()) {
            throw new IllegalArgumentException("Invalid Flow issuance configuration");
        }
        // Existing answeredAt timestamps use the server's local time.
        return Clock.systemDefaultZone();
    }
}