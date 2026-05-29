package com.inception.volume.api.service;

import com.inception.volume.api.dto.TopDrop;
import com.inception.volume.core.config.ProviderRegistry;
import com.inception.volume.core.repo.VolumeHourlyRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class VolumeQueryServiceTopDropsTest {

    @Test
    void brandNewProviderWithoutPreviousBucketAppearsWithNullDeltaPct() {
        VolumeHourlyRepository repo = mock(VolumeHourlyRepository.class);
        ProviderRegistry registry = mock(ProviderRegistry.class);

        Object[] established = new Object[]{"facebook", "page", "cm", 100L, 200L};
        Object[] brandNew = new Object[]{"instagram", "social:instagram", "cm", 42L, 0L};

        when(repo.topDrops(any(Instant.class), any(Instant.class), any(Instant.class), any(Instant.class), anyInt()))
                .thenReturn(List.of(established, brandNew));

        VolumeQueryService service = new VolumeQueryService(repo, registry);
        List<TopDrop> result = service.topDrops("24h", 10);

        assertThat(result).hasSize(2);

        TopDrop fb = result.get(0);
        assertThat(fb.provider()).isEqualTo("facebook");
        assertThat(fb.previousTotal()).isEqualTo(200L);
        assertThat(fb.delta()).isEqualTo(-100L);
        assertThat(fb.deltaPct()).isEqualTo(-0.5);

        TopDrop ig = result.get(1);
        assertThat(ig.provider()).isEqualTo("instagram");
        assertThat(ig.source()).isEqualTo("social:instagram");
        assertThat(ig.currentTotal()).isEqualTo(42L);
        assertThat(ig.previousTotal()).isZero();
        assertThat(ig.delta()).isEqualTo(42L);
        assertThat(ig.deltaPct()).isNull();
    }
}
