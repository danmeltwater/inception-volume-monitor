package com.inception.volume.core.config;

import com.inception.volume.core.domain.ProviderConfigEntity;
import com.inception.volume.core.repo.ProviderConfigRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * DB-backed registry of providers. Replaces direct injection of {@link ProvidersConfig}.
 *
 * <p>On every startup the registry reconciles the {@code provider_config} table against
 * the yaml-bound {@link ProvidersConfig}: missing rows are inserted, existing rows whose
 * providerType / sourceId / mediaTypes have drifted are updated. Runtime-created rows
 * (whose name is not in yaml) are left untouched and never deleted by reconciliation —
 * use the admin API/UI to remove them.</p>
 *
 * <p>Mutating methods refresh the snapshot synchronously so a write is visible to the
 * next call without waiting for the hourly tick.</p>
 */
@Service
public class ProviderRegistry {

    private static final Logger log = LoggerFactory.getLogger(ProviderRegistry.class);

    private final ProviderConfigRepository repo;
    private final ProvidersConfig yamlSeed;
    private volatile List<ProvidersConfig.Provider> snapshot = List.of();

    public ProviderRegistry(ProviderConfigRepository repo, ProvidersConfig yamlSeed) {
        this.repo = repo;
        this.yamlSeed = yamlSeed;
    }

    @PostConstruct
    @Transactional
    public void init() {
        if (yamlSeed != null && yamlSeed.providers() != null) {
            int inserted = 0;
            int updated = 0;
            for (ProvidersConfig.Provider p : yamlSeed.providers()) {
                var existing = repo.findById(p.name()).orElse(null);
                if (existing == null) {
                    repo.save(new ProviderConfigEntity(p.name(), p.providerType(),
                            p.sourceId(), List.copyOf(p.mediaTypes()), true));
                    inserted++;
                } else {
                    boolean changed = !java.util.Objects.equals(existing.getProviderType(), p.providerType())
                            || !java.util.Objects.equals(existing.getSourceId(), p.sourceId())
                            || !java.util.Objects.equals(existing.getMediaTypes(), p.mediaTypes());
                    if (changed) {
                        existing.setProviderType(p.providerType());
                        existing.setSourceId(p.sourceId());
                        existing.setMediaTypes(List.copyOf(p.mediaTypes()));
                        repo.save(existing);
                        updated++;
                    }
                }
            }
            if (inserted > 0 || updated > 0) {
                log.info("Reconciled provider_config from yaml: {} inserted, {} updated ({} total in yaml)",
                        inserted, updated, yamlSeed.providers().size());
            }
        }
        refresh();
    }

    public List<ProvidersConfig.Provider> snapshot() {
        return snapshot;
    }

    public List<ProvidersConfig.Provider> all() {
        return repo.findAllByOrderByNameAsc().stream().map(ProviderRegistry::toRecord).toList();
    }

    public Optional<ProvidersConfig.Provider> find(String name) {
        return repo.findById(name).map(ProviderRegistry::toRecord);
    }

    @Transactional
    public ProvidersConfig.Provider create(ProvidersConfig.Provider p) {
        if (repo.existsById(p.name())) {
            throw new IllegalStateException("Provider already exists: " + p.name());
        }
        repo.save(new ProviderConfigEntity(p.name(), p.providerType(), p.sourceId(),
                List.copyOf(p.mediaTypes()), true));
        refresh();
        return p;
    }

    @Transactional
    public ProvidersConfig.Provider update(String name, ProvidersConfig.Provider p) {
        ProviderConfigEntity e = repo.findById(name)
                .orElseThrow(() -> new IllegalArgumentException("Provider not found: " + name));
        e.setProviderType(p.providerType());
        e.setSourceId(p.sourceId());
        e.setMediaTypes(List.copyOf(p.mediaTypes()));
        repo.save(e);
        refresh();
        return p;
    }

    @Transactional
    public void delete(String name) {
        if (!repo.existsById(name)) {
            throw new IllegalArgumentException("Provider not found: " + name);
        }
        repo.deleteById(name);
        refresh();
    }

    public void refresh() {
        List<ProvidersConfig.Provider> next = repo.findAllByOrderByNameAsc().stream()
                .filter(ProviderConfigEntity::isEnabled)
                .map(ProviderRegistry::toRecord)
                .toList();
        this.snapshot = next;
        log.debug("ProviderRegistry refreshed with {} enabled providers", next.size());
    }

    static ProvidersConfig.Provider toRecord(ProviderConfigEntity e) {
        return new ProvidersConfig.Provider(e.getName(), e.getProviderType(),
                e.getSourceId(), List.copyOf(e.getMediaTypes()));
    }
}
