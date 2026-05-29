package com.inception.volume.collector.client;

import com.inception.volume.core.domain.AppSettingEntity;
import com.inception.volume.core.repo.AppSettingRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Single source of truth for the Meltwater API key at runtime.
 *
 * <p>Resolution order on each {@link #effectiveKey()} call:
 * <ol>
 *   <li>DB override row in {@code app_setting} keyed {@value #SETTING_KEY}, if present and non-blank.</li>
 *   <li>Env-injected {@link MeltwaterProperties#apiKey()} otherwise.</li>
 * </ol>
 *
 * <p>{@link #isConfigured()} reuses {@link MeltwaterProperties#isConfigured(String)}-style
 * predicate so the placeholder blacklist behaves identically whether the key comes
 * from env or DB. Override mutations hot-swap an {@link AtomicReference} so the
 * scheduler / client see them without restart.
 */
@Component
public class MeltwaterApiKeyResolver {

    public static final String SETTING_KEY = "meltwater.apiKey";

    private static final Logger log = LoggerFactory.getLogger(MeltwaterApiKeyResolver.class);

    private final MeltwaterProperties props;
    private final AppSettingRepository settings;

    /** Snapshot of the DB override; null when no override is active. */
    private final AtomicReference<Override> override = new AtomicReference<>(null);

    public MeltwaterApiKeyResolver(MeltwaterProperties props, AppSettingRepository settings) {
        this.props = props;
        this.settings = settings;
    }

    @PostConstruct
    void loadFromDb() {
        settings.findById(SETTING_KEY).ifPresent(row -> {
            override.set(new Override(row.getValue(), row.getUpdatedAt()));
            log.info("Loaded Meltwater API key override from DB (length={}, updatedAt={})",
                    row.getValue() == null ? 0 : row.getValue().length(), row.getUpdatedAt());
        });
    }

    /** @return the key that should be sent to Meltwater right now (override wins). */
    public String effectiveKey() {
        Override o = override.get();
        if (o != null && o.value() != null && !o.value().isBlank()) {
            return o.value();
        }
        return props.apiKey();
    }

    /** @return {@code true} only when the effective key is non-blank and not an obvious placeholder. */
    public boolean isConfigured() {
        return MeltwaterProperties.keyIsConfigured(effectiveKey());
    }

    /** @return where the effective key came from — useful for the admin UI. */
    public Source source() {
        Override o = override.get();
        if (o != null && o.value() != null && !o.value().isBlank()) {
            return Source.OVERRIDE;
        }
        if (props.apiKey() != null && !props.apiKey().isBlank()) {
            return Source.ENV;
        }
        return Source.NONE;
    }

    /** @return masked preview like {@code mk_l…7} (4 leading chars + last 1), or {@code "—"} when blank. */
    public String maskedPreview() {
        String k = effectiveKey();
        if (k == null || k.isBlank()) return "—";
        if (k.length() <= 5) return "*".repeat(k.length());
        return k.substring(0, 4) + "…" + k.substring(k.length() - 1);
    }

    /** @return when the active override was set, or {@link Optional#empty()} when env-sourced. */
    public Optional<Instant> overrideUpdatedAt() {
        Override o = override.get();
        return o == null ? Optional.empty() : Optional.ofNullable(o.updatedAt());
    }

    /**
     * Persist and hot-swap a new override. Rejects blank values and placeholder
     * prefixes so we never enable the "configured" path with junk.
     */
    public void setOverride(String newKey) {
        if (newKey == null || newKey.isBlank()) {
            throw new IllegalArgumentException("apiKey must not be blank");
        }
        if (!MeltwaterProperties.keyIsConfigured(newKey)) {
            throw new IllegalArgumentException(
                    "apiKey matches a placeholder prefix — refusing to persist");
        }
        settings.upsert(SETTING_KEY, newKey);
        Instant now = Instant.now();
        override.set(new Override(newKey, now));
        log.info("Meltwater API key override SET (length={}, source=admin-api)", newKey.length());
    }

    /** Remove the DB override (falls back to env). */
    public void clearOverride() {
        settings.deleteById(SETTING_KEY);
        override.set(null);
        log.info("Meltwater API key override CLEARED — falling back to env");
    }

    public enum Source { ENV, OVERRIDE, NONE }

    private record Override(String value, Instant updatedAt) {}
}
