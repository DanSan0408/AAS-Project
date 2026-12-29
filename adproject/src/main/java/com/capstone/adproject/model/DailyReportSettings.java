package com.capstone.adproject.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "daily_report_settings")
public class DailyReportSettings {

    public static final long SINGLETON_ID = 1L;

    @Id
    private Long id = SINGLETON_ID;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    /** DAILY, EVERY_12_HOURS, EVERY_6_HOURS, or WEEKLY */
    @Column(name = "frequency", nullable = false, length = 32)
    private String frequency = "DAILY";

    /** 24-hour HH:mm in the configured timezone, e.g. 09:00 */
    @Column(name = "send_time", nullable = false, length = 10)
    private String sendTime = "09:00";

    /** Used when frequency == WEEKLY (MONDAY..SUNDAY) */
    @Column(name = "day_of_week", length = 16)
    private String dayOfWeek = "MONDAY";

    @Column(name = "timezone", nullable = false, length = 64)
    private String timezone = "Asia/Kuala_Lumpur";

    @Column(name = "last_sent_at")
    private LocalDateTime lastSentAt;

    @Column(name = "updated_by", length = 120)
    private String updatedBy;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public String getFrequency() { return frequency; }
    public void setFrequency(String frequency) { this.frequency = frequency; }

    public String getSendTime() { return sendTime; }
    public void setSendTime(String sendTime) { this.sendTime = sendTime; }

    public String getDayOfWeek() { return dayOfWeek; }
    public void setDayOfWeek(String dayOfWeek) { this.dayOfWeek = dayOfWeek; }

    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }

    public LocalDateTime getLastSentAt() { return lastSentAt; }
    public void setLastSentAt(LocalDateTime lastSentAt) { this.lastSentAt = lastSentAt; }

    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
