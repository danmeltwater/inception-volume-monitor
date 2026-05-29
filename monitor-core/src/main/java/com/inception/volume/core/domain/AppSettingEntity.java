package com.inception.volume.core.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Generic runtime setting persisted in the {@code app_setting} table. Used for
 * operator-managed overrides (e.g. {@code meltwater.apiKey}) that need to
 * survive jar restarts without redeploying a new env.
 */
@Entity
@Table(name = "app_setting")
public class AppSettingEntity {

    @Id
    @Column(name = "key", nullable = false)
    private String key;

    @Column(name = "value", nullable = false)
    private String value;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected AppSettingEntity() {}

    public AppSettingEntity(String key, String value) {
        this.key = key;
        this.value = value;
    }

    public String getKey() { return key; }
    public String getValue() { return value; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setValue(String v) { this.value = v; }
}
