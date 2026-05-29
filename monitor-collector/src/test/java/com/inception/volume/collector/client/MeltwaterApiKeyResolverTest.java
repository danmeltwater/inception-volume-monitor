package com.inception.volume.collector.client;

import com.inception.volume.core.domain.AppSettingEntity;
import com.inception.volume.core.repo.AppSettingRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MeltwaterApiKeyResolverTest {

    private static final MeltwaterProperties ENV_REAL = new MeltwaterProperties(
            null, "env-real-key-xyz", null, null, null, null);
    private static final MeltwaterProperties ENV_BLANK = new MeltwaterProperties(
            null, "", null, null, null, null);

    @Test
    void fallsBackToEnvWhenNoOverrideInDb() {
        AppSettingRepository repo = mock(AppSettingRepository.class);
        when(repo.findById(MeltwaterApiKeyResolver.SETTING_KEY)).thenReturn(Optional.empty());

        MeltwaterApiKeyResolver r = new MeltwaterApiKeyResolver(ENV_REAL, repo);
        r.loadFromDb();

        assertThat(r.effectiveKey()).isEqualTo("env-real-key-xyz");
        assertThat(r.source()).isEqualTo(MeltwaterApiKeyResolver.Source.ENV);
        assertThat(r.isConfigured()).isTrue();
    }

    @Test
    void loadsOverrideFromDbAtStartup() {
        AppSettingRepository repo = mock(AppSettingRepository.class);
        AppSettingEntity row = new AppSettingEntity(
                MeltwaterApiKeyResolver.SETTING_KEY, "db-override-key-1234");
        when(repo.findById(MeltwaterApiKeyResolver.SETTING_KEY)).thenReturn(Optional.of(row));

        MeltwaterApiKeyResolver r = new MeltwaterApiKeyResolver(ENV_REAL, repo);
        r.loadFromDb();

        assertThat(r.effectiveKey()).isEqualTo("db-override-key-1234");
        assertThat(r.source()).isEqualTo(MeltwaterApiKeyResolver.Source.OVERRIDE);
    }

    @Test
    void setOverridePersistsAndHotSwaps() {
        AppSettingRepository repo = mock(AppSettingRepository.class);
        when(repo.findById(MeltwaterApiKeyResolver.SETTING_KEY)).thenReturn(Optional.empty());

        MeltwaterApiKeyResolver r = new MeltwaterApiKeyResolver(ENV_BLANK, repo);
        r.loadFromDb();
        assertThat(r.isConfigured()).isFalse();

        r.setOverride("brand-new-real-key");

        verify(repo).upsert(eq(MeltwaterApiKeyResolver.SETTING_KEY), eq("brand-new-real-key"));
        assertThat(r.effectiveKey()).isEqualTo("brand-new-real-key");
        assertThat(r.source()).isEqualTo(MeltwaterApiKeyResolver.Source.OVERRIDE);
        assertThat(r.isConfigured()).isTrue();
        assertThat(r.overrideUpdatedAt()).isPresent();
    }

    @Test
    void clearOverrideRevertsToEnv() {
        AppSettingRepository repo = mock(AppSettingRepository.class);
        AppSettingEntity row = new AppSettingEntity(
                MeltwaterApiKeyResolver.SETTING_KEY, "db-override-key");
        when(repo.findById(MeltwaterApiKeyResolver.SETTING_KEY)).thenReturn(Optional.of(row));

        MeltwaterApiKeyResolver r = new MeltwaterApiKeyResolver(ENV_REAL, repo);
        r.loadFromDb();
        assertThat(r.source()).isEqualTo(MeltwaterApiKeyResolver.Source.OVERRIDE);

        r.clearOverride();

        verify(repo).deleteById(MeltwaterApiKeyResolver.SETTING_KEY);
        assertThat(r.effectiveKey()).isEqualTo("env-real-key-xyz");
        assertThat(r.source()).isEqualTo(MeltwaterApiKeyResolver.Source.ENV);
    }

    @Test
    void rejectsBlankOverride() {
        MeltwaterApiKeyResolver r = new MeltwaterApiKeyResolver(ENV_BLANK,
                mockEmptyRepo());

        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> r.setOverride(""));
        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> r.setOverride("   "));
    }

    @Test
    void rejectsPlaceholderOverride() {
        MeltwaterApiKeyResolver r = new MeltwaterApiKeyResolver(ENV_BLANK,
                mockEmptyRepo());

        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> r.setOverride("dummy-foo"));
        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> r.setOverride("YOUR-API-KEY"));
        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> r.setOverride("<replace-me>"));
    }

    @Test
    void sourceIsNoneWhenEnvBlankAndNoOverride() {
        MeltwaterApiKeyResolver r = new MeltwaterApiKeyResolver(ENV_BLANK, mockEmptyRepo());
        r.loadFromDb();
        assertThat(r.source()).isEqualTo(MeltwaterApiKeyResolver.Source.NONE);
        assertThat(r.isConfigured()).isFalse();
        assertThat(r.maskedPreview()).isEqualTo("—");
    }

    @Test
    void maskedPreviewHidesMostOfTheKey() {
        AppSettingRepository repo = mock(AppSettingRepository.class);
        when(repo.findById(MeltwaterApiKeyResolver.SETTING_KEY)).thenReturn(Optional.empty());
        MeltwaterApiKeyResolver r = new MeltwaterApiKeyResolver(
                new MeltwaterProperties(null, "abcdefghijZ", null, null, null, null), repo);

        assertThat(r.maskedPreview()).isEqualTo("abcd…Z");
    }

    private AppSettingRepository mockEmptyRepo() {
        AppSettingRepository repo = mock(AppSettingRepository.class);
        when(repo.findById(MeltwaterApiKeyResolver.SETTING_KEY)).thenReturn(Optional.empty());
        return repo;
    }
}
