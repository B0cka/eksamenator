package com.B0cka.ege.flow;

import com.B0cka.common.dto.FipiAnswerType;
import com.B0cka.ege.component.cache.TaskIdCache;
import com.B0cka.ege.component.cache.UserProgressCache;
import com.B0cka.ege.config.FlowProperties;
import com.B0cka.ege.entity.EntitlementEntity;
import com.B0cka.ege.entity.ImageEntity;
import com.B0cka.ege.entity.SolvedTaskEntity;
import com.B0cka.ege.entity.TaskEntity;
import com.B0cka.ege.entity.UserEntity;
import com.B0cka.ege.enums.FlowReason;
import com.B0cka.ege.enums.TaskMode;
import com.B0cka.ege.ex.NotFoundException;
import com.B0cka.ege.repository.AnalyticsRepository;
import com.B0cka.ege.repository.EntitlementRepository;
import com.B0cka.ege.repository.RecentTypeStatsProjection;
import com.B0cka.ege.repository.SolvedTaskRepository;
import com.B0cka.ege.repository.TaskRepository;
import com.B0cka.ege.repository.UserRepository;
import com.B0cka.ege.service.flow.FlowNextResult;
import com.B0cka.ege.service.StatsService;
import com.B0cka.ege.service.flow.FlowPolicy;
import com.B0cka.ege.service.impl.TaskHistoryService;
import com.B0cka.ege.service.impl.TaskServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static com.B0cka.ege.service.flow.FlowNextResult.State.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FlowTaskServiceTest {

    private static final String USER = "flow-user";
    private static final Instant INSTANT = Instant.parse("2026-01-20T21:30:00Z");
    private static final LocalDateTime NOW = LocalDateTime.ofInstant(INSTANT, ZoneOffset.UTC);

    @Mock private TaskRepository tasks;
    @Mock private UserProgressCache bankCache;
    @Mock private UserRepository users;
    @Mock private TaskIdCache taskIds;
    @Mock private TaskHistoryService bankHistory;
    @Mock private SolvedTaskRepository solved;
    @Mock private AnalyticsRepository analytics;
    @Mock private EntitlementRepository entitlements;
    @Mock private StatsService statsService;

    private TaskServiceImpl service;

    @BeforeEach
    void setUp() {
        FlowProperties properties = new FlowProperties();
        service = new TaskServiceImpl(tasks, bankCache, users, taskIds, bankHistory,
                solved, analytics, entitlements, new FlowPolicy(properties), properties,
                Clock.fixed(INSTANT, ZoneOffset.UTC), statsService);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(USER, null, List.of()));

        when(users.findByExternalId(USER)).thenReturn(Optional.of(UserEntity.builder().externalId(USER).build()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsOneTaskWithImagesAndPersistsFlowSynchronouslyWithoutBankCache() {
        when(analytics.findRecentTypeStats(USER, 11L, "rus")).thenReturn(List.of(stats("8", null, 0, 0)));

        TaskEntity excluded = task(1, "8", "FIPI");
        TaskEntity wrongSource = task(2, "8", "RESHU");
        TaskEntity selected = task(3, "8", "FIPI");
        selected.setImages(List.of(ImageEntity.builder().position(0).url("https://example.test/figure.png").build()));

        pool("8", List.of(excluded, wrongSource, selected));
        when(solved.findFlowIssuedTaskIdsSince(eq(USER), eq(11L), eq("rus"), any()))
                .thenReturn(Set.of(1L));

        FlowNextResult result = service.nextFlowTask(11L, "rus", "fipi");

        assertEquals(TASK, result.state());
        assertEquals("task-3", result.task().getId());
        assertEquals("FIPI", result.task().getSource());
        assertEquals("8", result.task().getType());
        assertEquals("<p>Question</p>", result.task().getQuestionHtml());
        assertEquals("<p>Solution</p>", result.task().getSolutionHtml());
        assertEquals("https://example.test/figure.png", result.task().getImages().getFirst().getUrl());
        assertEquals(7, result.remainingFree());
        assertEquals(FlowReason.EXPLORE, result.reason());

        ArgumentCaptor<SolvedTaskEntity> issuance = ArgumentCaptor.forClass(SolvedTaskEntity.class);
        verify(solved).saveAndFlush(issuance.capture());
        assertEquals(USER, issuance.getValue().getUserId());
        assertEquals(3L, issuance.getValue().getTaskId());
        assertEquals(TaskMode.FLOW, issuance.getValue().getMode());
        assertEquals("EXPLORE", issuance.getValue().getRecommendationReason());
        assertFalse(issuance.getValue().isMyself());
        assertNull(issuance.getValue().getCorrect());
        assertEquals(NOW, issuance.getValue().getAnsweredAt());

        verifyNoInteractions(bankCache, bankHistory);
    }

    @Test
    void eightSequentialFreeIssuancesThenDailyCompletedWithoutDuplicates() {
        when(analytics.findRecentTypeStats(USER, 11L, "rus")).thenReturn(List.of(stats("8", null, 0, 0)));

        List<TaskEntity> content = LongStream.rangeClosed(1, 9).mapToObj(id -> task(id, "8", "FIPI")).toList();
        pool("8", content);

        AtomicLong count = new AtomicLong();
        Set<Long> issuedIds = new HashSet<>();

        when(solved.countFlowIssuedBetween(eq(USER), any(), any())).thenAnswer(call -> count.get());
        when(solved.findFlowIssuedTaskIdsSince(eq(USER), eq(11L), eq("rus"), any()))
                .thenAnswer(call -> Set.copyOf(issuedIds));
        when(solved.saveAndFlush(any())).thenAnswer(call -> {
            SolvedTaskEntity issued = call.getArgument(0);
            assertTrue(issuedIds.add(issued.getTaskId()));
            count.incrementAndGet();
            return issued;
        });

        for (int i = 0; i < 8; i++) {
            FlowNextResult result = service.nextFlowTask(11L, "rus", null);
            assertEquals(TASK, result.state());
            assertEquals(7 - i, result.remainingFree());
        }

        FlowNextResult completed = service.nextFlowTask(11L, "rus", null);
        assertEquals(DAILY_COMPLETED, completed.state());
        assertEquals(0, completed.remainingFree());
        assertNull(completed.task());

        verify(solved, times(8)).saveAndFlush(any());
        verify(analytics, times(8)).findRecentTypeStats(USER, 11L, "rus");
        verifyNoInteractions(bankCache, bankHistory);
    }

    @Test
    void readsFreshEntitlementOnNextRequestWithoutChangingAuthentication() {
        when(solved.countFlowIssuedBetween(eq(USER), any(), any())).thenReturn(8L);

        EntitlementEntity active = EntitlementEntity.builder().expiresAt(INSTANT.plusSeconds(60)).build();
        EntitlementEntity expired = EntitlementEntity.builder().expiresAt(INSTANT).build();
        when(entitlements.findByUserExternalId(USER))
                .thenReturn(Optional.empty(), Optional.of(active), Optional.of(expired));

        when(analytics.findRecentTypeStats(USER, 11L, "rus")).thenReturn(List.of(stats("8", null, 0, 0)));
        pool("8", List.of(task(1, "8", "FIPI")));

        var authentication = SecurityContextHolder.getContext().getAuthentication();

        assertEquals(DAILY_COMPLETED, service.nextFlowTask(11L, "rus", null).state());

        FlowNextResult afterPayment = service.nextFlowTask(11L, "rus", null);
        assertEquals(TASK, afterPayment.state());
        assertNull(afterPayment.remainingFree());

        assertEquals(DAILY_COMPLETED, service.nextFlowTask(11L, "rus", null).state());

        assertSame(authentication, SecurityContextHolder.getContext().getAuthentication());
        verify(entitlements, times(3)).findByUserExternalId(USER);
        verify(solved).saveAndFlush(any());
    }

    @Test
    void usesProductDayBoundariesInStorageTimeZone() {
        service.nextFlowTask(11L, "rus", null);

        verify(solved).countFlowIssuedBetween(USER,
                LocalDateTime.of(2026, 1, 20, 21, 0),
                LocalDateTime.of(2026, 1, 21, 21, 0));
        verify(solved).findFlowIssuedTaskIdsSince(USER, 11L, "rus", NOW.minusDays(1));
    }

    @Test
    void exhaustedPreferredTypeFallsBackToAnotherTypeWithoutClearingHistory() {
        when(analytics.findRecentTypeStats(USER, 11L, "rus"))
                .thenReturn(List.of(stats("8", 0.8, 8, 8), stats("9", null, 0, 0)));

        pool("8", List.of(task(1, "8", "FIPI")));
        pool("9", List.of(task(2, "9", "FIPI")));
        when(solved.findFlowIssuedTaskIdsSince(eq(USER), eq(11L), eq("rus"), any())).thenReturn(Set.of(1L));

        FlowNextResult result = service.nextFlowTask(11L, "rus", "FIPI");

        assertEquals("9", result.task().getType());
        assertEquals(FlowReason.EXPLORE, result.reason());
        verify(solved).saveAndFlush(any());
        verifyNoInteractions(bankCache, bankHistory);
    }

    @Test
    void strictlyHonorsSourceAndDoesNotSpendQuotaWhenNothingIsAvailable() {
        when(analytics.findRecentTypeStats(USER, 11L, "rus")).thenReturn(List.of(stats("8", null, 0, 0)));
        pool("8", List.of(task(1, "8", "RESHU")));
        when(solved.countFlowIssuedBetween(eq(USER), any(), any())).thenReturn(3L);

        FlowNextResult result = service.nextFlowTask(11L, "rus", "FIPI");

        assertEquals(NO_TASKS_AVAILABLE, result.state());
        assertNull(result.task());
        assertNull(result.reason());
        assertEquals(5, result.remainingFree());

        verify(solved, never()).saveAndFlush(any());
        verifyNoInteractions(bankCache, bankHistory);
    }

    @Test
    void excludesUnsupportedContentAndStaleCacheEntriesFromOtherScopes() {
        when(analytics.findRecentTypeStats(USER, 11L, "rus")).thenReturn(List.of(stats("8", null, 0, 0)));

        List<TaskEntity> content = new ArrayList<>();
        for (long id = 1; id <= 7; id++) content.add(task(id, "8", "FIPI"));
        content.get(0).setAnswer(null);
        content.get(1).setAnswer("  ");
        content.get(2).setAnswerType(FipiAnswerType.UNKNOWN);
        content.get(3).setAnswerType(FipiAnswerType.OPEN_ANSWER);
        content.get(4).setGrade(9L);
        content.get(5).setSubject("math");
        content.get(6).setTaskType("9");

        pool("8", content);

        assertEquals(NO_TASKS_AVAILABLE, service.nextFlowTask(11L, "rus", null).state());
        verify(solved, never()).saveAndFlush(any());
    }

    @Test
    void databaseFallbackForEmptyIdCacheUsesTheSameSelectionPath() {
        when(analytics.findRecentTypeStats(USER, 11L, "rus")).thenReturn(List.of(stats("8", null, 0, 0)));
        when(tasks.findIdsByGradeAndTaskTypeAndSubject(11L, "8", "rus")).thenReturn(List.of(1L));
        when(tasks.findAllById(Set.of(1L))).thenReturn(List.of(task(1, "8", "FIPI")));

        assertEquals(TASK, service.nextFlowTask(11L, "rus", null).state());
        verify(tasks).findIdsByGradeAndTaskTypeAndSubject(11L, "8", "rus");
    }

    @Test
    void persistenceFailurePropagatesInsteadOfReturningUncountedTask() {
        when(analytics.findRecentTypeStats(USER, 11L, "rus")).thenReturn(List.of(stats("8", null, 0, 0)));
        pool("8", List.of(task(1, "8", "FIPI")));

        RuntimeException failure = new RuntimeException("database unavailable");
        when(solved.saveAndFlush(any())).thenThrow(failure);

        assertSame(failure, assertThrows(RuntimeException.class, () -> service.nextFlowTask(11L, "rus", null)));
        verifyNoInteractions(bankCache, bankHistory);
    }

    @Test
    void noCandidatesIsNormalOutcomeAndUnknownUserIsRejected() {
        assertEquals(NO_TASKS_AVAILABLE, service.nextFlowTask(11L, "rus", null).state());
        verify(solved, never()).saveAndFlush(any());

        clearInvocations(solved, analytics, entitlements);
        when(users.findByExternalId(USER)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.nextFlowTask(11L, "rus", null));
        verifyNoInteractions(solved, analytics, entitlements);
    }

    private void pool(String type, List<TaskEntity> content) {
        Set<Long> ids = content.stream().map(TaskEntity::getId).collect(Collectors.toSet());
        when(taskIds.getIdsByTypeAndGradeAndSubject(type, 11L, "rus")).thenReturn(ids);
        when(tasks.findAllById(ids)).thenReturn(content);
    }

    private static TaskEntity task(long id, String type, String source) {
        return TaskEntity.builder().id(id).externalId("task-" + id).grade(11L).subject("rus")
                .taskType(type).source(source).answer("1").questionHtml("<p>Question</p>")
                .solutionHtml("<p>Solution</p>").build();
    }

    private static Stats stats(String type, Double accuracy, long attempts, long distinct) {
        return new Stats(type, accuracy, attempts, distinct);
    }

    private record Stats(String type, Double accuracy, Long attempts, Long distinct)
            implements RecentTypeStatsProjection {
        public String getTaskType() { return type; }
        public Double getRecentAccuracy() { return accuracy; }
        public Long getAttemptCount() { return attempts; }
        public Long getDistinctTaskCount() { return distinct; }
        public LocalDateTime getLastAttemptAt() { return attempts == 0 ? null : NOW; }
    }
}