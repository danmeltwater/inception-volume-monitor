package com.inception.volume.core.repo;

import com.inception.volume.core.domain.BackfillCursorEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface BackfillCursorRepository
        extends JpaRepository<BackfillCursorEntity, BackfillCursorEntity.Key> {

    /**
     * Insert a new cursor row or no-op if it already exists. Used by the validator
     * to seed missing tuples at {@code now - lookbackDays} without clobbering an
     * existing cursor mid-flight.
     */
    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO backfill_cursor
                (provider, source_id, media_type, last_completed_hour, validated_at, updated_at)
            VALUES
                (:provider, :sourceId, :mediaType, :hour, :validatedAt, now())
            ON CONFLICT (provider, source_id, media_type) DO NOTHING
            """, nativeQuery = true)
    int seedIfAbsent(@Param("provider") String provider,
                     @Param("sourceId") String sourceId,
                     @Param("mediaType") String mediaType,
                     @Param("hour") Instant hour,
                     @Param("validatedAt") Instant validatedAt);

    /**
     * Advance the cursor to {@code hour} only if {@code hour} is strictly newer
     * than the existing value. Idempotent and safe under concurrent ticks.
     */
    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO backfill_cursor
                (provider, source_id, media_type, last_completed_hour, validated_at, updated_at)
            VALUES
                (:provider, :sourceId, :mediaType, :hour, now(), now())
            ON CONFLICT (provider, source_id, media_type)
            DO UPDATE SET
                last_completed_hour = GREATEST(backfill_cursor.last_completed_hour, EXCLUDED.last_completed_hour),
                updated_at          = now()
            """, nativeQuery = true)
    int upsertCursor(@Param("provider") String provider,
                     @Param("sourceId") String sourceId,
                     @Param("mediaType") String mediaType,
                     @Param("hour") Instant hour);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE backfill_cursor
               SET validated_at = :validatedAt,
                   updated_at   = now()
             WHERE provider = :provider
               AND source_id = :sourceId
               AND media_type = :mediaType
            """, nativeQuery = true)
    int markValidated(@Param("provider") String provider,
                      @Param("sourceId") String sourceId,
                      @Param("mediaType") String mediaType,
                      @Param("validatedAt") Instant validatedAt);

    default Optional<BackfillCursorEntity> findByTuple(String provider, String sourceId, String mediaType) {
        return findById(new BackfillCursorEntity.Key(provider, sourceId, mediaType));
    }

    List<BackfillCursorEntity> findByKey_ProviderAndKey_MediaType(String provider, String mediaType);

    @Query(value = """
            SELECT * FROM backfill_cursor
             WHERE validated_at < :beforeTs
             ORDER BY validated_at ASC
            """, nativeQuery = true)
    List<BackfillCursorEntity> findStale(@Param("beforeTs") Instant beforeTs);
}
