package com.inception.volume.collector.scheduler;

import com.inception.volume.collector.client.MeltwaterApiKeyResolver;
import com.inception.volume.collector.client.MeltwaterProperties;
import com.inception.volume.collector.scheduler.BackfillCursorValidator.ReadyTuple;
import com.inception.volume.core.config.ProviderRegistry;
import com.inception.volume.core.config.ProvidersConfig;
import com.inception.volume.core.repo.AppSettingRepository;
import com.inception.volume.core.repo.BackfillCursorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BackfillSchedulerTest {

    private static final Instant TICK = Instant.parse("2026-01-15T10:00:00Z");
    private static final int MAX_PER_TICK = 60;

    private BackfillCursorValidator validator;
    private BackfillCursorRepository cursors;
    private HourlyCollectorJob collectorJob;
    private ProviderRegistry providers;
    private BackfillScheduler scheduler;

    private final ProvidersConfig.Provider instagram = new ProvidersConfig.Provider(
            "instagram", "ir", "social:instagram", List.of("sc"));

    @BeforeEach
    void setUp() {
        validator = mock(BackfillCursorValidator.class);
        cursors = mock(BackfillCursorRepository.class);
        collectorJob = mock(HourlyCollectorJob.class);
        providers = mock(ProviderRegistry.class);
        MeltwaterProperties meltwaterProps = new MeltwaterProperties(
                null, "real-key", null, null, null, null);
        MeltwaterApiKeyResolver resolver = resolverFor(meltwaterProps);
        scheduler = new BackfillScheduler(validator, cursors, collectorJob, providers,
                meltwaterProps, resolver, true, MAX_PER_TICK);
        when(providers.find("instagram")).thenReturn(Optional.of(instagram));
    }

    private static MeltwaterApiKeyResolver resolverFor(MeltwaterProperties props) {
        AppSettingRepository settings = mock(AppSettingRepository.class);
        when(settings.findById(MeltwaterApiKeyResolver.SETTING_KEY)).thenReturn(Optional.empty());
        return new MeltwaterApiKeyResolver(props, settings);
    }

    @Test
    void schedulerSkipsTickWhenApiKeyNotConfigured() {
        BackfillCursorValidator v = mock(BackfillCursorValidator.class);
        HourlyCollectorJob job = mock(HourlyCollectorJob.class);
        MeltwaterProperties missing = new MeltwaterProperties(
                null, "dummy-key", null, null, null, null);
        BackfillScheduler s = new BackfillScheduler(
                v, mock(BackfillCursorRepository.class), job,
                mock(ProviderRegistry.class), missing, resolverFor(missing),
                true, MAX_PER_TICK);

        s.runTick();

        verify(v, never()).validate(any());
        verify(job, never()).collectRange(any(), any(), any(), any(), any());
    }

    @Test
    void noFetchesWhenValidatorReturnsEmpty() {
        when(validator.validate(any())).thenReturn(List.of());

        scheduler.runTick(TICK);

        verify(collectorJob, never()).collectRange(any(), any(), any(), any(), any());
        verify(cursors, never()).upsertCursor(any(), any(), any(), any());
    }

    @Test
    void caughtUpTupleSchedulesNothing() {
        Instant cursor = TICK.minus(1, ChronoUnit.HOURS);  // already at upper bound
        when(validator.validate(any())).thenReturn(List.of(new ReadyTuple(
                "instagram", "social:instagram", "sc", cursor)));

        scheduler.runTick(TICK);

        verify(collectorJob, never()).collectRange(any(), any(), any(), any(), any());
    }

    @Test
    void newTupleSchedulesExactlyMaxHoursPerTick() {
        // Brand-new tuple seeded at 90 days back — far exceeds maxHoursPerTick.
        Instant cursor = TICK.minus(90 * 24, ChronoUnit.HOURS);
        when(validator.validate(any())).thenReturn(List.of(new ReadyTuple(
                "instagram", "social:instagram", "sc", cursor)));

        scheduler.runTick(TICK);

        verify(collectorJob, times(MAX_PER_TICK))
                .collectRange(any(), any(), any(), any(), any());
    }

    @Test
    void schedulesOnlyUpToOneHourBeforeTick() {
        // Cursor 4h behind tick: nextStart = tick-3h, upperBound = tick-1h
        // → exactly 2 hours scheduled (capped by upper bound, not maxHoursPerTick).
        Instant cursor = TICK.minus(4, ChronoUnit.HOURS);
        when(validator.validate(any())).thenReturn(List.of(new ReadyTuple(
                "instagram", "social:instagram", "sc", cursor)));

        scheduler.runTick(TICK);

        verify(collectorJob, times(2))
                .collectRange(any(), any(), any(), any(), any());
    }

    @Test
    void listenerOnSuccessAdvancesCursorOnFailureDoesNot() {
        Instant cursor = TICK.minus(3, ChronoUnit.HOURS);  // schedules 1 hour
        Instant hourStart = TICK.minus(2, ChronoUnit.HOURS);
        when(validator.validate(any())).thenReturn(List.of(new ReadyTuple(
                "instagram", "social:instagram", "sc", cursor)));

        ArgumentCaptor<HourlyCollectorJob.CollectionListener> listenerCaptor =
                ArgumentCaptor.forClass(HourlyCollectorJob.CollectionListener.class);

        scheduler.runTick(TICK);

        verify(collectorJob).collectRange(eq(hourStart), eq(TICK.minus(1, ChronoUnit.HOURS)),
                any(), any(), listenerCaptor.capture());

        HourlyCollectorJob.CollectionListener l = listenerCaptor.getValue();

        l.onSuccess(instagram, "sc", hourStart);
        verify(cursors).upsertCursor("instagram", "social:instagram", "sc", hourStart);

        l.onFailure(instagram, "sc", hourStart);
        // Still only the one upsertCursor call from onSuccess.
        verify(cursors, times(1)).upsertCursor(any(), any(), any(), any());
    }

    @Test
    void disabledFlagSkipsTick() {
        MeltwaterProperties props = new MeltwaterProperties(null, "real-key", null, null, null, null);
        BackfillScheduler disabled = new BackfillScheduler(validator, cursors, collectorJob,
                providers, props, resolverFor(props),
                false, MAX_PER_TICK);

        disabled.runTick();

        verify(validator, never()).validate(any());
        verify(collectorJob, never()).collectRange(any(), any(), any(), any(), any());
    }

    @Test
    void tupleWhoseProviderVanishedMidTickIsSkipped() {
        Instant cursor = TICK.minus(5, ChronoUnit.HOURS);
        when(validator.validate(any())).thenReturn(List.of(new ReadyTuple(
                "ghost", "social:ghost", "sc", cursor)));
        when(providers.find("ghost")).thenReturn(Optional.empty());

        scheduler.runTick(TICK);

        verify(collectorJob, never()).collectRange(any(), any(), any(), any(), any());
    }

    @Test
    void predicatesFilterToTheTuple() {
        Instant cursor = TICK.minus(3, ChronoUnit.HOURS);
        when(validator.validate(any())).thenReturn(List.of(new ReadyTuple(
                "instagram", "social:instagram", "sc", cursor)));

        scheduler.runTick(TICK);

        verify(collectorJob).collectRange(any(), any(),
                argThat(pred -> pred.test(instagram)
                        && !pred.test(new ProvidersConfig.Provider(
                                "facebook", "ir", "social:facebook", List.of("sc")))),
                argThat(pred -> pred.test("sc") && !pred.test("vi")),
                any());
    }
}
