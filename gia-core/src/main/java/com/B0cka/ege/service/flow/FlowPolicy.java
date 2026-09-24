package com.B0cka.ege.service.flow;

import com.B0cka.ege.config.FlowProperties;
import com.B0cka.ege.enums.FlowReason;
import com.B0cka.ege.repository.RecentTypeStatsProjection;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class FlowPolicy {

    public static final String ALGORITHM_VERSION = "flow-v0";

    private final int minimumAttempts;
    private final int minimumDistinctTasks;
    private final double weakAccuracyThreshold;
    private final Duration reviewAfter;
    private final int maxConsecutiveType;
    private final int diversityWindow;
    private final List<FlowReason> reasonPreferences;

    public FlowPolicy(FlowProperties properties) {
        minimumAttempts = properties.getMinimumAttempts();
        minimumDistinctTasks = properties.getMinimumDistinctTasks();
        weakAccuracyThreshold = properties.getWeakAccuracyThreshold();
        reviewAfter = Objects.requireNonNull(properties.getReviewAfter(), "flow.review-after");
        maxConsecutiveType = properties.getMaxConsecutiveType();
        diversityWindow = properties.getDiversityWindow();
        reasonPreferences = List.copyOf(properties.getReasonPreferences());

        // Recent analytics supplies at most eight attempts/distinct tasks.
        if (minimumAttempts < 1 || minimumAttempts > 8
                || minimumDistinctTasks < 1 || minimumDistinctTasks > 8
                || !Double.isFinite(weakAccuracyThreshold)
                || weakAccuracyThreshold < 0 || weakAccuracyThreshold > 1
                || reviewAfter.isNegative() || reviewAfter.isZero()
                || maxConsecutiveType < 1 || diversityWindow < maxConsecutiveType
                || reasonPreferences.isEmpty()) {
            throw new IllegalArgumentException("Invalid Flow policy configuration");
        }
    }

    public FlowReason classify(RecentTypeStatsProjection stats, LocalDateTime now) {
        Objects.requireNonNull(stats, "stats");
        Objects.requireNonNull(now, "now");
        Double accuracy = stats.getRecentAccuracy();
        LocalDateTime lastAttemptAt = stats.getLastAttemptAt();

        if (count(stats.getAttemptCount()) < minimumAttempts
                || count(stats.getDistinctTaskCount()) < minimumDistinctTasks
                || accuracy == null || !Double.isFinite(accuracy) || lastAttemptAt == null) {
            return FlowReason.EXPLORE;
        }
        if (accuracy < weakAccuracyThreshold) {
            return FlowReason.WEAK;
        }
        if (!lastAttemptAt.isAfter(now.minus(reviewAfter))) {
            return FlowReason.REVIEW;
        }
        return FlowReason.NORMAL;
    }

    /**
     * Caller supplies candidate stats and recent FLOW-issued types, newest first,
     * scoped to the same user, grade and subject. No history or counter is kept here.
     * issuedToday is the number already issued, not a quota or a session position.
     */
    public Optional<Decision> chooseNext(
            List<RecentTypeStatsProjection> stats,
            List<String> recentIssuedTypes,
            long issuedToday,
            LocalDateTime now) {
        Objects.requireNonNull(stats, "stats");
        Objects.requireNonNull(recentIssuedTypes, "recentIssuedTypes");
        Objects.requireNonNull(now, "now");
        if (issuedToday < 0) {
            throw new IllegalArgumentException("issuedToday must not be negative");
        }

        List<String> history = List.copyOf(recentIssuedTypes.subList(
                0, Math.min(recentIssuedTypes.size(), diversityWindow)));

        List<Candidate> candidates = stats.stream()
                .map(s -> new Candidate(s.getTaskType(), classify(s, now), count(s.getAttemptCount())))
                .toList();

        if (candidates.isEmpty()) {
            return Optional.empty();
        }

        // Enforce diversity before choosing a category, so fallback can break a streak.
        if (history.size() >= maxConsecutiveType) {
            String lastType = history.get(0);
            boolean atLimit = history.stream().limit(maxConsecutiveType).allMatch(lastType::equals);
            boolean hasAlternative = candidates.stream().anyMatch(c -> !c.taskType().equals(lastType));
            if (atLimit && hasAlternative) {
                candidates = candidates.stream().filter(c -> !c.taskType().equals(lastType)).toList();
            }
        }

        FlowReason preferred = reasonPreferences.get((int) (issuedToday % reasonPreferences.size()));
        List<Candidate> preferredCandidates = candidates.stream().filter(c -> c.reason() == preferred).toList();
        List<Candidate> pool = preferredCandidates.isEmpty() ? candidates : preferredCandidates;

        Map<String, Long> issuedCounts = history.stream()
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));

        Comparator<Candidate> representation = Comparator
                .comparingLong((Candidate c) -> issuedCounts.getOrDefault(c.taskType(), 0L))
                .thenComparingLong(Candidate::attemptCount);

        Candidate leastRepresented = pool.stream().min(representation).orElseThrow();

        List<Candidate> ties = pool.stream()
                .filter(c -> representation.compare(c, leastRepresented) == 0)
                .sorted(Comparator.comparing(Candidate::taskType))
                .toList();

        // Rotate ties deterministically; list order and global minimum accuracy do not decide.
        Candidate chosen = ties.get((int) (issuedToday % ties.size()));
        return Optional.of(new Decision(chosen.taskType(), chosen.reason()));
    }

    private static long count(Long value) {
        return value == null ? 0 : value;
    }

    public record Decision(String taskType, FlowReason reason) {}

    private record Candidate(String taskType, FlowReason reason, long attemptCount) {}
}