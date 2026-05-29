package com.inception.volume.core.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "backfill_job")
public class BackfillJobEntity {

    public enum Status {
        PENDING, RUNNING, COMPLETED, FAILED
    }

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "from_ts", nullable = false)
    private Instant fromTs;

    @Column(name = "to_ts", nullable = false)
    private Instant toTs;

    @Column(name = "provider")
    private String provider;

    @Column(name = "media_type")
    private String mediaType;

    @Column(name = "total_hours", nullable = false)
    private int totalHours;

    @Column(name = "scheduled_hours", nullable = false)
    private int scheduledHours;

    @Column(name = "completed_hours", nullable = false)
    private int completedHours;

    @Column(name = "failed_hours", nullable = false)
    private int failedHours;

    @Column(name = "status", nullable = false)
    private String status;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected BackfillJobEntity() {}

    public BackfillJobEntity(UUID id, Instant fromTs, Instant toTs,
                             String provider, String mediaType,
                             int totalHours, Status status) {
        this.id = id;
        this.fromTs = fromTs;
        this.toTs = toTs;
        this.provider = provider;
        this.mediaType = mediaType;
        this.totalHours = totalHours;
        this.status = status.name();
    }

    public UUID getId() { return id; }
    public Instant getFromTs() { return fromTs; }
    public Instant getToTs() { return toTs; }
    public String getProvider() { return provider; }
    public String getMediaType() { return mediaType; }
    public int getTotalHours() { return totalHours; }
    public int getScheduledHours() { return scheduledHours; }
    public int getCompletedHours() { return completedHours; }
    public int getFailedHours() { return failedHours; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setScheduledHours(int v) { this.scheduledHours = v; }
    public void setCompletedHours(int v) { this.completedHours = v; }
    public void setFailedHours(int v) { this.failedHours = v; }
    public void setStatus(Status s) { this.status = s.name(); }
}
