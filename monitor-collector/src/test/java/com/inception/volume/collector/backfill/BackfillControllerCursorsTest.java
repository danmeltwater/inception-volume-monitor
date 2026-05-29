package com.inception.volume.collector.backfill;

import com.inception.volume.core.domain.BackfillCursorEntity;
import com.inception.volume.core.repo.BackfillCursorRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

class BackfillControllerCursorsTest {

    @Test
    void cursorsEndpointSurfacesAllRowsSortedWithComputedLag() {
        BackfillService service = Mockito.mock(BackfillService.class);
        BackfillCursorRepository repo = Mockito.mock(BackfillCursorRepository.class);

        Instant ref = Instant.now().truncatedTo(ChronoUnit.HOURS);
        BackfillCursorEntity a = new BackfillCursorEntity(
                new BackfillCursorEntity.Key("twitter", "twitter:hadid", "sc"),
                ref.minus(5, ChronoUnit.HOURS), ref.minus(10, ChronoUnit.MINUTES));
        BackfillCursorEntity b = new BackfillCursorEntity(
                new BackfillCursorEntity.Key("instagram", "social:instagram", "cm"),
                ref.minus(2160, ChronoUnit.HOURS), ref.minus(1, ChronoUnit.MINUTES));
        when(repo.findAll()).thenReturn(List.of(a, b));

        var ctrl = new BackfillController(service, repo, true, "0 15 * * * *", 90, 60);
        CursorsResponse res = ctrl.cursors();

        assertThat(res.scheduler()).isEqualTo(
                new SchedulerConfigView(true, "0 15 * * * *", 90, 60));
        assertThat(res.generatedAt()).isEqualTo(res.generatedAt().truncatedTo(ChronoUnit.HOURS));
        assertThat(res.cursors()).extracting(CursorView::provider, CursorView::mediaType)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("instagram", "cm"),
                        org.assertj.core.groups.Tuple.tuple("twitter", "sc"));
        assertThat(res.cursors().get(0).hoursBehindNow()).isBetween(2159L, 2161L);
        assertThat(res.cursors().get(1).hoursBehindNow()).isBetween(4L, 6L);
    }

    @Test
    void cursorsEndpointClampsNegativeLagToZero() {
        BackfillService service = Mockito.mock(BackfillService.class);
        BackfillCursorRepository repo = Mockito.mock(BackfillCursorRepository.class);

        Instant future = Instant.now().truncatedTo(ChronoUnit.HOURS).plus(2, ChronoUnit.HOURS);
        BackfillCursorEntity row = new BackfillCursorEntity(
                new BackfillCursorEntity.Key("p", "s", "m"), future, Instant.now());
        when(repo.findAll()).thenReturn(List.of(row));

        var ctrl = new BackfillController(service, repo, false, "0 15 * * * *", 90, 60);
        CursorsResponse res = ctrl.cursors();

        assertThat(res.scheduler().enabled()).isFalse();
        assertThat(res.cursors()).hasSize(1);
        assertThat(res.cursors().get(0).hoursBehindNow()).isZero();
    }
}
