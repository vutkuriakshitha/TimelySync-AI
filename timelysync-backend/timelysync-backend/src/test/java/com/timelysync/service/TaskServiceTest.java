package com.timelysync.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.timelysync.exception.ForbiddenActionException;
import com.timelysync.model.PostAnalysis;
import com.timelysync.model.RiskAnalysis;
import com.timelysync.model.Task;
import com.timelysync.model.User;
import com.timelysync.repository.TaskRepository;
import com.timelysync.util.TimeUtil;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TaskServiceTest {

    @Mock private TaskRepository taskRepository;
    @Mock private AiClientService aiClientService;
    @Mock private FileStorageService fileStorageService;
    @Mock private UserStatsService userStatsService;
    @Mock private NotificationService notificationService;

    @InjectMocks private TaskService taskService;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId("user-1");
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));
        when(taskRepository.findByUserIdAndStatus(anyString(), anyString())).thenReturn(List.of());
    }

    private Task task(String id, String ownerId, int hoursFromNow) {
        Task task = new Task();
        task.setId(id);
        task.setUserId(ownerId);
        task.setTitle("Task " + id);
        task.setStatus("ACTIVE");
        task.setDueDate(TimeUtil.nowUtc().plusHours(hoursFromNow));
        return task;
    }

    @Test
    void cannotReadAnotherUsersTask() {
        when(taskRepository.findById("t1")).thenReturn(Optional.of(task("t1", "someone-else", 5)));
        assertThrows(ForbiddenActionException.class, () -> taskService.getTaskById("t1", user));
    }

    @Test
    void firstRiskPredictionFreezesTheBaselineAndEditsDoNotChangeIt() {
        Task t = task("t1", "user-1", 20);
        when(aiClientService.predictFailureRisk(any(), anyDouble(), anyDouble()))
                .thenAnswer(inv -> {
                    Task arg = inv.getArgument(0);
                    int base = arg.getRiskScoreAtCreation() == null ? 0 : arg.getRiskScoreAtCreation();
                    int score = 60 + base / 10; // depends on the baseline, like the real model
                    return new RiskAnalysis(score, "WARNING", List.of(), "failure-rf-v1");
                });

        taskService.computeAndAttachRisk(t, user);
        assertEquals(60, t.getRiskScoreAtCreation());
        int first = t.getRiskAnalysis().getRiskScore();

        taskService.computeAndAttachRisk(t, user); // e.g. the task was saved again unchanged
        taskService.computeAndAttachRisk(t, user);
        assertEquals(60, t.getRiskScoreAtCreation());
        assertEquals(first, t.getRiskAnalysis().getRiskScore());
    }

    @Test
    void fallbackPredictionDoesNotBecomeTheBaseline() {
        Task t = task("t1", "user-1", 20);
        when(aiClientService.predictFailureRisk(any(), anyDouble(), anyDouble()))
                .thenReturn(new RiskAnalysis(55, "WARNING", List.of(), "fallback-v1"));

        taskService.computeAndAttachRisk(t, user);

        assertEquals(null, t.getRiskScoreAtCreation());
        assertEquals("fallback-v1", t.getRiskAnalysis().getModelVersion());
    }

    @Test
    void refreshOnlyRecalculatesStaleScores() {
        Task fresh = task("fresh", "user-1", 48);
        fresh.setRiskScoreAtCreation(30);
        fresh.setRiskAnalysis(new RiskAnalysis(30, "SAFE", List.of(), "failure-rf-v1"));

        Task stale = task("stale", "user-1", 48);
        stale.setRiskScoreAtCreation(30);
        RiskAnalysis old = new RiskAnalysis(30, "SAFE", List.of(), "failure-rf-v1");
        old.setComputedAt(TimeUtil.nowUtc().minusHours(3));
        stale.setRiskAnalysis(old);

        when(taskRepository.findByUserIdAndStatus("user-1", "ACTIVE")).thenReturn(List.of(fresh, stale));
        when(aiClientService.predictFailureRisk(any(), anyDouble(), anyDouble()))
                .thenReturn(new RiskAnalysis(45, "WARNING", List.of(), "failure-rf-v1"));

        assertEquals(1, taskService.refreshStaleRisk(user));
        assertEquals(45, stale.getRiskAnalysis().getRiskScore());
        assertEquals(30, fresh.getRiskAnalysis().getRiskScore());
    }

    @Test
    void completingBeforeTheDeadlineIsOnTime() {
        Task t = task("t1", "user-1", 5);
        when(taskRepository.findById("t1")).thenReturn(Optional.of(t));
        when(aiClientService.predictPostAnalysis(any(), anyBoolean(), anyLong(), anyDouble(), anyDouble()))
                .thenAnswer(inv -> new PostAnalysis(inv.getArgument(1), inv.getArgument(2), List.of(), "ok", "v"));

        Task done = taskService.completeTask("t1", user, null);

        assertEquals("COMPLETED", done.getStatus());
        assertTrue(done.getPostAnalysis().isCompletedOnTime());
        verify(userStatsService).recordTaskCompletion(user, true);
        verify(fileStorageService, never()).store(any(), anyString());
    }

    @Test
    void completingAfterTheDeadlineIsLateByAtLeastOneDay() {
        Task t = task("t1", "user-1", -3);
        when(taskRepository.findById("t1")).thenReturn(Optional.of(t));
        when(aiClientService.predictPostAnalysis(any(), anyBoolean(), anyLong(), anyDouble(), anyDouble()))
                .thenAnswer(inv -> new PostAnalysis(inv.getArgument(1), inv.getArgument(2), List.of(), "ok", "v"));

        Task done = taskService.completeTask("t1", user, null);

        assertFalse(done.getPostAnalysis().isCompletedOnTime());
        assertEquals(1, done.getPostAnalysis().getDaysLate());
        verify(userStatsService).recordTaskCompletion(user, false);
        verify(aiClientService, times(1)).sendOutcomeFeedback(eq(done), eq(false), eq(1L), anyDouble(), anyDouble());
    }
}
