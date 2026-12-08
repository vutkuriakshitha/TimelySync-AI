package com.timelysync.model;

import com.timelysync.util.TimeUtil;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "users")
public class User {

    @Id
    private String id;

    private String username;

    @Indexed(unique = true)
    private String email;

    private String password;

    private String name;
    private String bio;
    private String avatar;

    private List<String> roles = new ArrayList<>(List.of("ROLE_USER"));

    private Integer streakDays = 0;
    private Integer level = 1;
    private Integer xpPoints = 0;

    private String accountType = "standard";

    /** Reminder preferences, edited on the Settings page. */
    private Boolean emailNotifications = true;
    private Boolean inAppReminders = true;
    private Integer reminderLeadMinutes = 60;

    /** Increased on password change or reset; tokens with an older value are rejected. */
    private Integer tokenVersion = 0;

    private LocalDateTime lastActivityDate;
    private LocalDateTime createdAt = TimeUtil.nowUtc();

    @Indexed
    private String passwordResetTokenHash;
    private LocalDateTime passwordResetTokenExpiry;

    public User() {}

    public boolean wantsEmailReminders() { return !Boolean.FALSE.equals(emailNotifications); }
    public boolean wantsInAppReminders() { return !Boolean.FALSE.equals(inAppReminders); }
    public int reminderLeadMinutesOrDefault() { return reminderLeadMinutes != null ? reminderLeadMinutes : 60; }

    public Boolean getEmailNotifications() { return emailNotifications; }
    public void setEmailNotifications(Boolean emailNotifications) { this.emailNotifications = emailNotifications; }

    public Boolean getInAppReminders() { return inAppReminders; }
    public void setInAppReminders(Boolean inAppReminders) { this.inAppReminders = inAppReminders; }

    public Integer getReminderLeadMinutes() { return reminderLeadMinutes; }
    public void setReminderLeadMinutes(Integer reminderLeadMinutes) { this.reminderLeadMinutes = reminderLeadMinutes; }

    public int getTokenVersionOrZero() { return tokenVersion != null ? tokenVersion : 0; }
    public Integer getTokenVersion() { return tokenVersion; }
    public void setTokenVersion(Integer tokenVersion) { this.tokenVersion = tokenVersion; }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }

    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }

    public List<String> getRoles() { return roles; }
    public void setRoles(List<String> roles) { this.roles = roles; }

    public Integer getStreakDays() { return streakDays; }
    public void setStreakDays(Integer streakDays) { this.streakDays = streakDays; }

    public Integer getLevel() { return level; }
    public void setLevel(Integer level) { this.level = level; }

    public Integer getXpPoints() { return xpPoints; }
    public void setXpPoints(Integer xpPoints) { this.xpPoints = xpPoints; }

    public String getAccountType() { return accountType; }
    public void setAccountType(String accountType) { this.accountType = accountType; }


    public LocalDateTime getLastActivityDate() { return lastActivityDate; }
    public void setLastActivityDate(LocalDateTime lastActivityDate) { this.lastActivityDate = lastActivityDate; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public String getPasswordResetTokenHash() { return passwordResetTokenHash; }
    public void setPasswordResetTokenHash(String passwordResetTokenHash) { this.passwordResetTokenHash = passwordResetTokenHash; }

    public LocalDateTime getPasswordResetTokenExpiry() { return passwordResetTokenExpiry; }
    public void setPasswordResetTokenExpiry(LocalDateTime passwordResetTokenExpiry) { this.passwordResetTokenExpiry = passwordResetTokenExpiry; }
}
