package com.B0cka.ege.flow;

import com.B0cka.ege.config.FlowProperties;
import com.B0cka.ege.enums.FlowReason;
import com.B0cka.ege.repository.RecentTypeStatsProjection;
import com.B0cka.ege.service.flow.FlowPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static com.B0cka.ege.enums.FlowReason.*;
import static org.junit.jupiter.api.Assertions.*;

class FlowPolicyTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 20, 12, 0);
    private final FlowPolicy policy = new FlowPolicy(new FlowProperties());

    @ParameterizedTest(name = "{0}")
    @MethodSource("classificationCases")
    void classifiesRecentEvidence(String name, Stats stats, FlowReason expected) {
        assertEquals(expected, policy.classify(stats, NOW));
    }

    static Stream<Arguments> classificationCases() {
        return Stream.of(
                Arguments.of("no history", stats("8", null, 0, 0, null), EXPLORE),
                Arguments.of("not enough attempts", stats("8", 1.0, 4, 4, NOW), EXPLORE),
                Arguments.of("not enough distinct tasks", stats("8", 1.0, 8, 3, NOW), EXPLORE),
                Arguments.of("repeating one task is not sufficient", stats("8", 1.0, 8, 1, NOW), EXPLORE),
                Arguments.of("below accuracy threshold", stats("8", 0.599, 5, 4, NOW), WEAK),
                Arguments.of("exact accuracy threshold", stats("8", 0.60, 5, 4, NOW), NORMAL),
                Arguments.of("exact review boundary", stats("8", 0.75, 8, 4, NOW.minusDays(7)), REVIEW),
                Arguments.of("before review boundary", stats("8", 0.75, 8, 4, NOW.minusDays(7).plusSeconds(1)), NORMAL),
                Arguments.of("weak has priority over review", stats("8", 0.25, 8, 4, NOW.minusDays(30)), WEAK),
                Arguments.of("old errors followed by six successes", stats("8", 0.75, 8, 7, NOW), NORMAL),
                Arguments.of("one error after strong results", stats("8", 0.875, 8, 8, NOW), NORMAL),
                Arguments.of("unknown accuracy", stats("8", null, 8, 4, NOW), EXPLORE),
                Arguments.of("unknown last attempt", stats("8", 1.0, 8, 4, null), EXPLORE)
        );
    }

    @Test
    void followsPreferenceMixOnEachRequestAndCyclesForFurtherIssuances() {
        List<RecentTypeStatsProjection> candidates = List.of(
                known("8", 0.8), known("9", 0.2), unseen("10"),
                stats("11", 0.9, 8, 8, NOW.minusDays(8)));

        List<FlowReason> expected = List.of(NORMAL, WEAK, EXPLORE, REVIEW, WEAK, EXPLORE, REVIEW, WEAK);
        List<String> history = new ArrayList<>();

        for (int issued = 0; issued < 16; issued++) {
            FlowPolicy.Decision decision = policy.chooseNext(candidates, history, issued, NOW).orElseThrow();
            assertEquals(expected.get(issued % 8), decision.reason());
            history.add(0, decision.taskType());
        }
    }

    @Test
    void exploreRemainsAvailableWhenWeakTopicsExist() {
        List<RecentTypeStatsProjection> candidates = List.of(
                known("8", 0.0), known("9", 0.125), unseen("10"));

        List<String> history = new ArrayList<>();
        for (int issued = 0; issued < 16; issued++) {
            FlowPolicy.Decision decision = policy.chooseNext(candidates, history, issued, NOW).orElseThrow();
            if (issued % 8 == 2 || issued % 8 == 5) {
                assertEquals(EXPLORE, decision.reason());
                assertEquals("10", decision.taskType());
            }
            history.add(0, decision.taskType());
        }
    }

    @Test
    void fallsBackToAvailableTypesAndReportsTheirActualReason() {
        FlowPolicy.Decision decision = policy.chooseNext(
                List.of(known("8", 0.2), stats("9", 0.8, 8, 8, NOW.minusDays(10))),
                List.of("8"), 0, NOW).orElseThrow();
        assertEquals(new FlowPolicy.Decision("9", REVIEW), decision);
    }

    @Test
    void prefersLessIssuedWeakTypeInsteadOfGlobalMinimumAccuracy() {
        FlowPolicy.Decision decision = policy.chooseNext(
                List.of(known("8", 0.0), known("9", 0.5)),
                List.of("8", "9", "8"), 1, NOW).orElseThrow();
        assertEquals(new FlowPolicy.Decision("9", WEAK), decision);
    }

    @Test
    void prefersLessPracticedTypeWhenIssuanceCountsAreEqual() {
        FlowPolicy.Decision decision = policy.chooseNext(
                List.of(stats("8", 0.5, 4, 3, NOW), stats("9", 0.0, 1, 1, NOW)),
                List.of(), 2, NOW).orElseThrow();
        assertEquals(new FlowPolicy.Decision("9", EXPLORE), decision);
    }

    @Test
    void breaksConsecutiveLimitEvenWhenItRequiresAnotherCategory() {
        FlowPolicy.Decision decision = policy.chooseNext(
                List.of(known("8", 0.1), known("9", 0.8)),
                List.of("8", "8"), 1, NOW).orElseThrow();
        assertEquals(new FlowPolicy.Decision("9", NORMAL), decision);
    }

    @Test
    void allowsOnlyAvailableTypeAndDoesNotMistakeOldStreakForCurrentOne() {
        assertEquals("8", policy.chooseNext(
                List.of(known("8", 0.1)), List.of("8", "8", "8"), 1, NOW).orElseThrow().taskType());

        assertEquals("8", policy.chooseNext(
                List.of(known("8", 0.1), known("9", 0.8)),
                List.of("8", "9", "8", "8"), 1, NOW).orElseThrow().taskType());
    }

    @Test
    void newUserExploresDifferentTypesWithoutTripleStreaks() {
        List<RecentTypeStatsProjection> candidates = new ArrayList<>();
        for (int type = 1; type <= 12; type++) {
            candidates.add(unseen(Integer.toString(type)));
        }

        List<String> history = new ArrayList<>();
        for (int issued = 0; issued < 48; issued++) {
            FlowPolicy.Decision decision = policy.chooseNext(candidates, history, issued, NOW).orElseThrow();
            assertEquals(EXPLORE, decision.reason());
            if (history.size() >= 2 && history.get(0).equals(history.get(1))) {
                assertNotEquals(history.get(0), decision.taskType());
            }
            history.add(0, decision.taskType());
        }
        assertEquals(12, new HashSet<>(history).size());
    }

    @Test
    void sameInputsAreDeterministicIndependentOfCandidateOrderAndPreviousCalls() {
        List<RecentTypeStatsProjection> candidates = List.of(unseen("8"), unseen("9"), unseen("10"));
        List<String> history = List.of("8", "9");

        var expected = policy.chooseNext(candidates, history, 2, NOW);
        policy.chooseNext(List.of(known("12", 0.0)), List.of("12"), 100, NOW);

        assertEquals(expected, policy.chooseNext(candidates.reversed(), history, 2, NOW));
        assertEquals(List.of("8", "9"), history);
    }

    @Test
    void handlesEmptyCandidatesAndRejectsNegativeIssuanceCount() {
        assertTrue(policy.chooseNext(List.of(), List.of(), 0, NOW).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> policy.chooseNext(List.of(unseen("8")), List.of(), -1, NOW));
    }

    @Test
    void bindsAndAppliesCustomConfiguration() {
        FlowProperties properties = new Binder(new MapConfigurationPropertySource(Map.of(
                "flow.minimum-attempts", "2",
                "flow.minimum-distinct-tasks", "2",
                "flow.weak-accuracy-threshold", "0.8",
                "flow.review-after", "2d",
                "flow.max-consecutive-type", "1",
                "flow.diversity-window", "3",
                "flow.reason-preferences", "REVIEW,EXPLORE"
        ))).bind("flow", Bindable.of(FlowProperties.class)).get();

        FlowPolicy custom = new FlowPolicy(properties);

        assertEquals(WEAK, custom.classify(stats("8", 0.75, 2, 2, NOW), NOW));
        assertEquals(EXPLORE, custom.classify(stats("8", 0.9, 2, 1, NOW), NOW));
        assertEquals(NORMAL, custom.classify(stats("8", 0.8, 2, 2, NOW), NOW));

        List<RecentTypeStatsProjection> candidates = List.of(
                stats("8", 0.8, 2, 2, NOW.minusDays(2)), unseen("9"));

        assertEquals(new FlowPolicy.Decision("8", REVIEW),
                custom.chooseNext(candidates, List.of(), 0, NOW).orElseThrow());
        assertEquals(new FlowPolicy.Decision("9", EXPLORE),
                custom.chooseNext(candidates, List.of("8"), 0, NOW).orElseThrow());
        assertEquals(EXPLORE, custom.chooseNext(candidates, List.of(), 1, NOW).orElseThrow().reason());

        assertEquals("8", custom.chooseNext(
                List.of(known("8", 0.9), known("9", 0.9)),
                List.of("x", "y", "x", "8", "8", "8"), 0, NOW).orElseThrow().taskType());
    }

    @Test
    void snapshotsConfigurationWithoutDependingOnLaterMutations() {
        FlowProperties properties = new FlowProperties();
        List<FlowReason> preferences = new ArrayList<>(properties.getReasonPreferences());
        properties.setReasonPreferences(preferences);

        FlowPolicy snapshot = new FlowPolicy(properties);

        preferences.clear();
        properties.setWeakAccuracyThreshold(0.95);

        assertEquals(NORMAL, snapshot.classify(known("8", 0.75), NOW));
        assertEquals(NORMAL, snapshot.chooseNext(List.of(known("8", 0.75)), List.of(), 0, NOW)
                .orElseThrow().reason());
    }

    @ParameterizedTest
    @MethodSource("invalidSettings")
    void rejectsUnusableConfiguration(Consumer<FlowProperties> change) {
        FlowProperties properties = new FlowProperties();
        change.accept(properties);
        assertThrows(IllegalArgumentException.class, () -> new FlowPolicy(properties));
    }

    static Stream<Consumer<FlowProperties>> invalidSettings() {
        return Stream.of(
                p -> p.setMinimumAttempts(0),
                p -> p.setMinimumAttempts(9),
                p -> p.setMinimumDistinctTasks(0),
                p -> p.setMinimumDistinctTasks(9),
                p -> p.setWeakAccuracyThreshold(-0.1),
                p -> p.setWeakAccuracyThreshold(1.1),
                p -> p.setWeakAccuracyThreshold(Double.NaN),
                p -> p.setReviewAfter(Duration.ZERO),
                p -> p.setReviewAfter(Duration.ofDays(-1)),
                p -> p.setMaxConsecutiveType(0),
                p -> p.setDiversityWindow(1),
                p -> p.setReasonPreferences(List.of())
        );
    }

    private static Stats known(String type, double accuracy) {
        return stats(type, accuracy, 8, 8, NOW);
    }

    private static Stats unseen(String type) {
        return stats(type, null, 0, 0, null);
    }

    private static Stats stats(String type, Double accuracy, long attempts, long distinct, LocalDateTime time) {
        return new Stats(type, accuracy, attempts, distinct, time);
    }

    private record Stats(String type, Double accuracy, Long attempts, Long distinct, LocalDateTime time)
            implements RecentTypeStatsProjection {
        public String getTaskType() { return type; }
        public Double getRecentAccuracy() { return accuracy; }
        public Long getAttemptCount() { return attempts; }
        public Long getDistinctTaskCount() { return distinct; }
        public LocalDateTime getLastAttemptAt() { return time; }
    }
}