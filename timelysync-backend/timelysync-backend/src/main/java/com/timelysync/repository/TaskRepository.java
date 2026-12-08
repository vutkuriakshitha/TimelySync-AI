package com.timelysync.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.timelysync.model.Task;

public interface TaskRepository extends MongoRepository<Task, String> {

    List<Task> findByUserId(String userId);

    List<Task> findByUserIdAndStatus(String userId, String status);

    List<Task> findByUserIdAndStatusAndDueDateBefore(String userId, String status, LocalDateTime dueDate);

    /** Active tasks due in the given window that haven't had a reminder yet. */
    List<Task> findByStatusAndReminderSentAtIsNullAndDueDateBetween(String status, LocalDateTime from, LocalDateTime to);

    long countByUserId(String userId);

    long countByUserIdAndStatus(String userId, String status);

    /** Completed tasks that were finished on or before their deadline. */
    long countByUserIdAndStatusAndPostAnalysisCompletedOnTimeTrue(String userId, String status);

    void deleteByUserId(String userId);
}
