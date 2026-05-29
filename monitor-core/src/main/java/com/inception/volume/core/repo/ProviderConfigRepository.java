package com.inception.volume.core.repo;

import com.inception.volume.core.domain.ProviderConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface ProviderConfigRepository extends JpaRepository<ProviderConfigEntity, String> {

    List<ProviderConfigEntity> findAllByOrderByNameAsc();

    @Transactional
    @Modifying
    @Query(value = """
            UPDATE provider_config
               SET provider_type = :providerType,
                   source_id     = :sourceId,
                   media_types   = CAST(:mediaTypes AS text[]),
                   enabled       = :enabled,
                   updated_at    = now()
             WHERE name = :name
            """, nativeQuery = true)
    int updateExisting(@Param("name") String name,
                       @Param("providerType") String providerType,
                       @Param("sourceId") String sourceId,
                       @Param("mediaTypes") String mediaTypesArrayLiteral,
                       @Param("enabled") boolean enabled);
}
