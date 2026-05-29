package com.inception.volume.core.repo;

import com.inception.volume.core.domain.BackfillJobEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Repository
public interface BackfillJobRepository extends JpaRepository<BackfillJobEntity, UUID> {

    List<BackfillJobEntity> findTop50ByOrderByCreatedAtDesc();

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE backfill_job
               SET completed_hours = completed_hours + :delta,
                   updated_at      = now()
             WHERE id = :id
            """, nativeQuery = true)
    int incrementCompleted(@Param("id") UUID id, @Param("delta") int delta);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE backfill_job
               SET failed_hours = failed_hours + :delta,
                   updated_at   = now()
             WHERE id = :id
            """, nativeQuery = true)
    int incrementFailed(@Param("id") UUID id, @Param("delta") int delta);

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE backfill_job
               SET status     = :status,
                   updated_at = now()
             WHERE id = :id
            """, nativeQuery = true)
    int setStatus(@Param("id") UUID id, @Param("status") String status);
}
