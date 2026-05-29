package com.inception.volume.collector.scheduler;

import com.inception.volume.core.config.ProviderRegistry;
import com.inception.volume.core.config.ProvidersConfig;
import com.inception.volume.core.domain.BackfillCursorEntity;
import com.inception.volume.core.repo.BackfillCursorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BackfillCursorValidatorTest {

    private static final int LOOKBACK_DAYS = 90;
    private static final Instant TICK = Instant.parse("2026-01-15T10:00:00Z");
    private static final Instant SEED_FLOOR = TICK.minus(Duration.ofDays(LOOKBACK_DAYS));

    private ProviderRegistry registry;
    private BackfillCursorRepository repo;
    private BackfillCursorValidator validator;

    @BeforeEach
    void setUp() {
        registry = mock(ProviderRegistry.class);
        repo = mock(BackfillCursorRepository.class);
        validator = new BackfillCursorValidator(registry, repo, LOOKBACK_DAYS);
    }

    @Test
    void seedsMissingCursorAtLookbackFloor() {
        ProvidersConfig.Provider p = new ProvidersConfig.Provider(
                "instagram", "ir", "social:instagram", List.of("sc"));
        when(registry.snapshot()).thenReturn(List.of(p));
        when(repo.findByTuple("instagram", "social:instagram", "sc"))
                .thenReturn(java.util.Optional.empty());
        when(repo.findByKey_ProviderAndKey_MediaType("instagram", "sc")).thenReturn(List.of());

        List<BackfillCursorValidator.ReadyTuple> ready = validator.validate(TICK);

        verify(repo).seedIfAbsent("instagram", "social:instagram", "sc", SEED_FLOOR, TICK);
        verify(repo, never()).markValidated(any(), any(), any(), any());
        assertThat(ready).singleElement().satisfies(t -> {
            assertThat(t.provider()).isEqualTo("instagram");
            assertThat(t.sourceId()).isEqualTo("social:instagram");
            assertThat(t.mediaType()).isEqualTo("sc");
            assertThat(t.cursorHour()).isEqualTo(SEED_FLOOR);
        });
    }

    @Test
    void reseedsWhenSourceIdDrifted() {
        ProvidersConfig.Provider p = new ProvidersConfig.Provider(
                "youtube", "ir", "social:youtube_v2", List.of("vi"));
        when(registry.snapshot()).thenReturn(List.of(p));
        when(repo.findByTuple("youtube", "social:youtube_v2", "vi"))
                .thenReturn(java.util.Optional.empty());
        BackfillCursorEntity stale = new BackfillCursorEntity(
                new BackfillCursorEntity.Key("youtube", "social:youtube", "vi"),
                TICK.minus(48, ChronoUnit.HOURS), TICK.minus(1, ChronoUnit.HOURS));
        when(repo.findByKey_ProviderAndKey_MediaType("youtube", "vi"))
                .thenReturn(List.of(stale));

        List<BackfillCursorValidator.ReadyTuple> ready = validator.validate(TICK);

        verify(repo).seedIfAbsent("youtube", "social:youtube_v2", "vi", SEED_FLOOR, TICK);
        assertThat(ready).singleElement().satisfies(t ->
                assertThat(t.sourceId()).isEqualTo("social:youtube_v2"));
    }

    @Test
    void existingCursorIsMarkedValidatedAndReturned() {
        ProvidersConfig.Provider p = new ProvidersConfig.Provider(
                "facebook", "ir", "social:facebook", List.of("cm"));
        when(registry.snapshot()).thenReturn(List.of(p));
        Instant existingHour = TICK.minus(36, ChronoUnit.HOURS);
        BackfillCursorEntity row = new BackfillCursorEntity(
                new BackfillCursorEntity.Key("facebook", "social:facebook", "cm"),
                existingHour, TICK.minus(1, ChronoUnit.HOURS));
        when(repo.findByTuple("facebook", "social:facebook", "cm"))
                .thenReturn(java.util.Optional.of(row));

        List<BackfillCursorValidator.ReadyTuple> ready = validator.validate(TICK);

        verify(repo).markValidated("facebook", "social:facebook", "cm", TICK);
        verify(repo, never()).seedIfAbsent(any(), any(), any(), any(), any());
        assertThat(ready).singleElement().satisfies(t -> {
            assertThat(t.provider()).isEqualTo("facebook");
            assertThat(t.cursorHour()).isEqualTo(existingHour);
        });
    }

    @Test
    void providerNotInRegistryIsExcluded() {
        when(registry.snapshot()).thenReturn(List.of());

        List<BackfillCursorValidator.ReadyTuple> ready = validator.validate(TICK);

        assertThat(ready).isEmpty();
        verify(repo, never()).markValidated(any(), any(), any(), any());
        verify(repo, never()).seedIfAbsent(any(), any(), any(), any(), any());
    }

    @Test
    void tickIsHourTruncatedBeforeUse() {
        ProvidersConfig.Provider p = new ProvidersConfig.Provider(
                "youtube", "ir", "social:youtube", List.of("vi"));
        when(registry.snapshot()).thenReturn(List.of(p));
        when(repo.findByTuple("youtube", "social:youtube", "vi"))
                .thenReturn(java.util.Optional.empty());
        when(repo.findByKey_ProviderAndKey_MediaType("youtube", "vi")).thenReturn(List.of());

        Instant midHour = TICK.plus(37, ChronoUnit.MINUTES).plus(42, ChronoUnit.SECONDS);
        validator.validate(midHour);

        // both arguments should be hour-truncated
        ArgumentCaptor<Instant> seedHour = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> validatedAt = ArgumentCaptor.forClass(Instant.class);
        verify(repo).seedIfAbsent(eq("youtube"), eq("social:youtube"), eq("vi"),
                seedHour.capture(), validatedAt.capture());
        assertThat(seedHour.getValue()).isEqualTo(SEED_FLOOR);
        assertThat(validatedAt.getValue()).isEqualTo(TICK);
    }

    @Test
    void invalidLookbackDaysRejected() {
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> new BackfillCursorValidator(registry, repo, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
