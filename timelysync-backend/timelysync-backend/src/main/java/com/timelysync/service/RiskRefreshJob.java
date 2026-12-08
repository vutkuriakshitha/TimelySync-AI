package com.timelysync.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.timelysync.model.User;
import com.timelysync.repository.UserRepository;

/**
 * Hourly job that keeps failure-risk scores current. A task's risk depends on how
 * many hours are left before its deadline, so a score computed when the task was
 * created goes stale as the deadline approaches. This job recalculates every
 * active task whose score is more than an hour old, and marks tasks whose deadline
 * has passed as overdue.
 */
@Component
public class RiskRefreshJob {

    private static final Logger logger = LoggerFactory.getLogger(RiskRefreshJob.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TaskService taskService;

    @Scheduled(initialDelayString = "${timelysync.ai.riskRefreshInitialDelayMs:120000}",
               fixedDelayString = "${timelysync.ai.riskRefreshIntervalMs:3600000}")
    public void refreshAllUsers() {
        int users = 0;
        int tasks = 0;
        for (User user : userRepository.findAll()) {
            try {
                tasks += taskService.refreshStaleRisk(user);
                users++;
            } catch (RuntimeException ex) {
                logger.warn("Risk refresh failed for user {}: {}", user.getId(), ex.getMessage());
            }
        }
        logger.info("Risk refresh finished: {} users checked, {} tasks recalculated", users, tasks);
    }
}
