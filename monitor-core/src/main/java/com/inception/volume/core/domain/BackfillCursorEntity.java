package com.inception.volume.core.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "backfill_cursor")
public class BackfillCursorEntity {

    @EmbeddedId
    private Key key;

    @Column(name = "last_completed_hour", nullable = false)
    private Instant lastCompletedHour;

    @Column(name = "validated_at", nullable = false)
    private Instant validatedAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected BackfillCursorEntity() {}

    public BackfillCursorEntity(Key key, Instant lastCompletedHour, Instant validatedAt) {
        this.key = key;
        this.lastCompletedHour = lastCompletedHour;
        this.validatedAt = validatedAt;
    }

    public Key getKey() { return key; }
    public Instant getLastCompletedHour() { return lastCompletedHour; }
    public Instant getValidatedAt() { return validatedAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setLastCompletedHour(Instant v) { this.lastCompletedHour = v; }
    public void setValidatedAt(Instant v) { this.validatedAt = v; }

    @Embeddable
    public static class Key implements Serializable {
        @Column(name = "provider", nullable = false)
        private String provider;

        @Column(name = "source_id", nullable = false)
        private String sourceId;

        @Column(name = "media_type", nullable = false)
        private String mediaType;

        protected Key() {}

        public Key(String provider, String sourceId, String mediaType) {
            this.provider = provider;
            this.sourceId = sourceId;
            this.mediaType = mediaType;
        }

        public String getProvider() { return provider; }
        public String getSourceId() { return sourceId; }
        public String getMediaType() { return mediaType; }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key k)) return false;
            return Objects.equals(provider, k.provider)
                    && Objects.equals(sourceId, k.sourceId)
                    && Objects.equals(mediaType, k.mediaType);
        }

        @Override
        public int hashCode() {
            return Objects.hash(provider, sourceId, mediaType);
        }
    }
}
