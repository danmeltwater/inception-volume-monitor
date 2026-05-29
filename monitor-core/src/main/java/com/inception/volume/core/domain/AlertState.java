package com.inception.volume.core.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "alert_state")
public class AlertState {

    @Id
    @Column(name = "alert_key")
    private String alertKey;

    @Column(name = "severity", nullable = false)
    private String severity;

    @Column(name = "opened_at", nullable = false)
    private Instant openedAt;

    @Column(name = "last_notified_at")
    private Instant lastNotifiedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    protected AlertState() {}

    public AlertState(String alertKey, String severity, Instant openedAt) {
        this.alertKey = alertKey;
        this.severity = severity;
        this.openedAt = openedAt;
    }

    public String getAlertKey() { return alertKey; }
    public String getSeverity() { return severity; }
    public Instant getOpenedAt() { return openedAt; }
    public Instant getLastNotifiedAt() { return lastNotifiedAt; }
    public Instant getResolvedAt() { return resolvedAt; }

    public void setSeverity(String severity) { this.severity = severity; }
    public void setLastNotifiedAt(Instant lastNotifiedAt) { this.lastNotifiedAt = lastNotifiedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }
}
