package com.inception.volume.core.repo;

import com.inception.volume.core.domain.VolumeHourly;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Repository
public interface VolumeHourlyRepository extends JpaRepository<VolumeHourly, VolumeHourly.Key> {

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO volume_hourly (provider, source_id, media_type, hour_bucket, doc_count, collected_at)
            VALUES (:provider, :sourceId, :mediaType, :hourBucket, :docCount, :collectedAt)
            ON CONFLICT (provider, source_id, media_type, hour_bucket)
            DO UPDATE SET doc_count = EXCLUDED.doc_count, collected_at = EXCLUDED.collected_at
            """, nativeQuery = true)
    int upsert(@Param("provider") String provider,
               @Param("sourceId") String sourceId,
               @Param("mediaType") String mediaType,
               @Param("hourBucket") Instant hourBucket,
               @Param("docCount") long docCount,
               @Param("collectedAt") Instant collectedAt);

    @Query(value = """
            SELECT date_trunc(:granularity, hour_bucket) AS bucket,
                   SUM(doc_count) AS total
            FROM volume_hourly
            WHERE (:provider IS NULL OR provider = :provider)
              AND (:sourceId IS NULL OR source_id = :sourceId)
              AND (:mediaType IS NULL OR media_type = :mediaType)
              AND hour_bucket >= :fromTs
              AND hour_bucket < :toTs
            GROUP BY bucket
            ORDER BY bucket
            """, nativeQuery = true)
    List<Object[]> aggregate(@Param("granularity") String granularity,
                             @Param("provider") String provider,
                             @Param("sourceId") String sourceId,
                             @Param("mediaType") String mediaType,
                             @Param("fromTs") Instant fromTs,
                             @Param("toTs") Instant toTs);

    @Query(value = """
            SELECT COALESCE(SUM(doc_count), 0)
            FROM volume_hourly
            WHERE (:provider IS NULL OR provider = :provider)
              AND (:sourceId IS NULL OR source_id = :sourceId)
              AND (:mediaType IS NULL OR media_type = :mediaType)
              AND hour_bucket >= :fromTs
              AND hour_bucket < :toTs
            """, nativeQuery = true)
    long sumWindow(@Param("provider") String provider,
                   @Param("sourceId") String sourceId,
                   @Param("mediaType") String mediaType,
                   @Param("fromTs") Instant fromTs,
                   @Param("toTs") Instant toTs);

    @Query(value = """
            SELECT provider, source_id, media_type,
                   SUM(CASE WHEN hour_bucket >= :curFrom AND hour_bucket < :curTo THEN doc_count ELSE 0 END) AS cur_total,
                   SUM(CASE WHEN hour_bucket >= :prevFrom AND hour_bucket < :prevTo THEN doc_count ELSE 0 END) AS prev_total
            FROM volume_hourly
            WHERE hour_bucket >= :prevFrom AND hour_bucket < :curTo
            GROUP BY provider, source_id, media_type
            ORDER BY
                CASE WHEN SUM(CASE WHEN hour_bucket >= :prevFrom AND hour_bucket < :prevTo THEN doc_count ELSE 0 END) = 0
                     THEN 1 ELSE 0 END ASC,
                (
                    SUM(CASE WHEN hour_bucket >= :prevFrom AND hour_bucket < :prevTo THEN doc_count ELSE 0 END)
                    - SUM(CASE WHEN hour_bucket >= :curFrom AND hour_bucket < :curTo THEN doc_count ELSE 0 END)
                ) DESC,
                provider ASC, source_id ASC, media_type ASC
            LIMIT :maxRows
            """, nativeQuery = true)
    List<Object[]> topDrops(@Param("curFrom") Instant curFrom,
                            @Param("curTo") Instant curTo,
                            @Param("prevFrom") Instant prevFrom,
                            @Param("prevTo") Instant prevTo,
                            @Param("maxRows") int maxRows);

    @Query(value = """
            SELECT provider, source_id, media_type, hour_bucket, doc_count
            FROM volume_hourly
            WHERE provider = :provider AND source_id = :sourceId AND media_type = :mediaType
              AND hour_bucket >= :fromTs AND hour_bucket < :toTs
            ORDER BY hour_bucket
            """, nativeQuery = true)
    List<Object[]> findRange(@Param("provider") String provider,
                             @Param("sourceId") String sourceId,
                             @Param("mediaType") String mediaType,
                             @Param("fromTs") Instant fromTs,
                             @Param("toTs") Instant toTs);
}
