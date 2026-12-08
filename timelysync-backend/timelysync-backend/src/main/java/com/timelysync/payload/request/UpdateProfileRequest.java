package com.timelysync.payload.request;

import jakarta.validation.constraints.Size;

public class UpdateProfileRequest {
    @Size(max = 100)
    private String name;

    @Size(max = 500)
    private String bio;

    private String avatar;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }

    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }

    private Boolean emailNotifications;
    private Boolean inAppReminders;

    @jakarta.validation.constraints.Min(value = 5, message = "Reminder must be at least 5 minutes before")
    @jakarta.validation.constraints.Max(value = 10080, message = "Reminder can be at most 7 days before")
    private Integer reminderLeadMinutes;

    public Boolean getEmailNotifications() { return emailNotifications; }
    public void setEmailNotifications(Boolean emailNotifications) { this.emailNotifications = emailNotifications; }

    public Boolean getInAppReminders() { return inAppReminders; }
    public void setInAppReminders(Boolean inAppReminders) { this.inAppReminders = inAppReminders; }

    public Integer getReminderLeadMinutes() { return reminderLeadMinutes; }
    public void setReminderLeadMinutes(Integer reminderLeadMinutes) { this.reminderLeadMinutes = reminderLeadMinutes; }
}
