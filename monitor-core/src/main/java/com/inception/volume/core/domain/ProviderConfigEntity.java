package com.inception.volume.core.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;

@Entity
@Table(name = "provider_config")
public class ProviderConfigEntity {

    @Id
    @Column(name = "name")
    private String name;

    @Column(name = "provider_type", nullable = false)
    private String providerType;

    @Column(name = "source_id", nullable = false)
    private String sourceId;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "media_types", nullable = false, columnDefinition = "text[]")
    private List<String> mediaTypes;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected ProviderConfigEntity() {}

    public ProviderConfigEntity(String name, String providerType, String sourceId,
                                List<String> mediaTypes, boolean enabled) {
        this.name = name;
        this.providerType = providerType;
        this.sourceId = sourceId;
        this.mediaTypes = mediaTypes;
        this.enabled = enabled;
    }

    public String getName() { return name; }
    public String getProviderType() { return providerType; }
    public String getSourceId() { return sourceId; }
    public List<String> getMediaTypes() { return mediaTypes; }
    public boolean isEnabled() { return enabled; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setProviderType(String providerType) { this.providerType = providerType; }
    public void setSourceId(String sourceId) { this.sourceId = sourceId; }
    public void setMediaTypes(List<String> mediaTypes) { this.mediaTypes = mediaTypes; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
}
