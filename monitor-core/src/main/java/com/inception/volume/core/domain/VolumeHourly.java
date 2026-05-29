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
@Table(name = "volume_hourly")
public class VolumeHourly {

    @EmbeddedId
    private Key key;

    @Column(name = "doc_count", nullable = false)
    private long docCount;

    @Column(name = "collected_at", nullable = false)
    private Instant collectedAt;

    protected VolumeHourly() {}

    public VolumeHourly(Key key, long docCount, Instant collectedAt) {
        this.key = key;
        this.docCount = docCount;
        this.collectedAt = collectedAt;
    }

    public Key getKey() { return key; }
    public long getDocCount() { return docCount; }
    public Instant getCollectedAt() { return collectedAt; }

    public void setDocCount(long docCount) { this.docCount = docCount; }
    public void setCollectedAt(Instant collectedAt) { this.collectedAt = collectedAt; }

    @Embeddable
    public static class Key implements Serializable {
        @Column(name = "provider", nullable = false)
        private String provider;

        @Column(name = "source_id", nullable = false)
        private String sourceId;

        @Column(name = "media_type", nullable = false)
        private String mediaType;

        @Column(name = "hour_bucket", nullable = false)
        private Instant hourBucket;

        protected Key() {}

        public Key(String provider, String sourceId, String mediaType, Instant hourBucket) {
            this.provider = provider;
            this.sourceId = sourceId;
            this.mediaType = mediaType;
            this.hourBucket = hourBucket;
        }

        public String getProvider() { return provider; }
        public String getSourceId() { return sourceId; }
        public String getMediaType() { return mediaType; }
        public Instant getHourBucket() { return hourBucket; }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key k)) return false;
            return Objects.equals(provider, k.provider)
                    && Objects.equals(sourceId, k.sourceId)
                    && Objects.equals(mediaType, k.mediaType)
                    && Objects.equals(hourBucket, k.hourBucket);
        }

        @Override
        public int hashCode() {
            return Objects.hash(provider, sourceId, mediaType, hourBucket);
        }
    }
}
