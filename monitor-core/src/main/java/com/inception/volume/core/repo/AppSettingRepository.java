package com.inception.volume.core.repo;

import com.inception.volume.core.domain.AppSettingEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface AppSettingRepository extends JpaRepository<AppSettingEntity, String> {

    /** Insert or update a setting value in one round-trip, refreshing {@code updated_at}. */
    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO app_setting (key, value, updated_at)
            VALUES (:key, :value, now())
            ON CONFLICT (key)
            DO UPDATE SET value = EXCLUDED.value, updated_at = now()
            """, nativeQuery = true)
    int upsert(@Param("key") String key, @Param("value") String value);
}
