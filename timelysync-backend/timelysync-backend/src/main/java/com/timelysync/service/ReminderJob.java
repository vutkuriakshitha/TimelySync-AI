package com.timelysync.service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.timelysync.model.Task;
import com.timelysync.model.User;
import com.timelysync.repository.TaskRepository;
import com.timelysync.repository.UserRepository;
import com.timelysync.util.TimeUtil;

/**
 * Sends one reminder per task before its deadline, using each user's settings
 * (how long before, in-app and/or email). Runs every 5 minutes.
 */
@Component
public class ReminderJob {

    private static final Logger logger = LoggerFactory.getLogger(ReminderJob.class);
    /** Largest lead time a user can pick on the Settings page (7 days). */
    private static final long MAX_LEAD_MINUTES = 7 * 24 * 60;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private EmailService emailService;

    @Scheduled(initialDelayString = "${timelysync.reminders.initialDelayMs:60000}",
               fixedDelayString = "${timelysync.reminders.intervalMs:300000}")
    public void sendDueReminders() {
        LocalDateTime now = TimeUtil.nowUtc();
        List<Task> candidates = taskRepository.findByStatusAndReminderSentAtIsNullAndDueDateBetween(
                "ACTIVE", now, now.plusMinutes(MAX_LEAD_MINUTES));
        Map<String, Optional<User>> users = new HashMap<>();
        int sent = 0;
        for (Task task : candidates) {
            Optional<User> owner = users.computeIfAbsent(task.getUserId(), userRepository::findById);
            if (owner.isEmpty()) continue;
            User user = owner.get();
            long minutesLeft = ChronoUnit.MINUTES.between(now, task.getDueDate());
            if (minutesLeft > user.reminderLeadMinutesOrDefault()) continue;

            if (user.wantsInAppReminders()) {
                notificationService.createNotification(user.getId(), "reminder",
                        "\"" + task.getTitle() + "\" is due in " + describe(minutesLeft) + ".", task.getId());
            }
            if (user.wantsEmailReminders()) {
                emailService.sendDeadlineReminder(user.getEmail(), user.getName(), task.getTitle(),
                        task.getId(), minutesLeft);
            }
            task.setReminderSentAt(now);
            taskRepository.save(task);
            sent++;
        }
        if (sent > 0) {
            logger.info("Sent {} deadline reminders", sent);
        }
    }

    static String describe(long minutesLeft) {
        if (minutesLeft >= 2 * 24 * 60) return (minutesLeft / (24 * 60)) + " days";
        if (minutesLeft >= 120) return (minutesLeft / 60) + " hours";
        return Math.max(minutesLeft, 1) + " minutes";
    }
}
