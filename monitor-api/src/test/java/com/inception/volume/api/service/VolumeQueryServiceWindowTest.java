package com.inception.volume.api.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VolumeQueryServiceWindowTest {

    @Test
    void parsesKnownWindowAliases() {
        assertThat(VolumeQueryService.parseWindow("hour")).isEqualTo(Duration.ofHours(1));
        assertThat(VolumeQueryService.parseWindow("24h")).isEqualTo(Duration.ofHours(24));
        assertThat(VolumeQueryService.parseWindow("day")).isEqualTo(Duration.ofHours(24));
        assertThat(VolumeQueryService.parseWindow("7d")).isEqualTo(Duration.ofDays(7));
        assertThat(VolumeQueryService.parseWindow("30d")).isEqualTo(Duration.ofDays(30));
    }

    @Test
    void parsesNumericSuffixWindows() {
        assertThat(VolumeQueryService.parseWindow("6h")).isEqualTo(Duration.ofHours(6));
        assertThat(VolumeQueryService.parseWindow("2d")).isEqualTo(Duration.ofDays(2));
    }

    @Test
    void rejectsUnknownWindows() {
        assertThatThrownBy(() -> VolumeQueryService.parseWindow("foo"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
