package com.inception.volume.collector.client;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MeltwaterPropertiesTest {

    @Test
    void blankOrNullApiKeyIsNotConfigured() {
        assertThat(propsWithKey(null).isConfigured()).isFalse();
        assertThat(propsWithKey("").isConfigured()).isFalse();
        assertThat(propsWithKey("   ").isConfigured()).isFalse();
    }

    @Test
    void obviousPlaceholdersAreNotConfigured() {
        assertThat(propsWithKey("dummy-key-for-startup").isConfigured()).isFalse();
        assertThat(propsWithKey("DUMMY").isConfigured()).isFalse();
        assertThat(propsWithKey("your-api-key").isConfigured()).isFalse();
        assertThat(propsWithKey("placeholder").isConfigured()).isFalse();
        assertThat(propsWithKey("<API_KEY>").isConfigured()).isFalse();
        assertThat(propsWithKey("todo").isConfigured()).isFalse();
        assertThat(propsWithKey("CHANGEME").isConfigured()).isFalse();
        assertThat(propsWithKey("test-fixture-key").isConfigured()).isFalse();
        assertThat(propsWithKey("fake-key").isConfigured()).isFalse();
    }

    @Test
    void realKeysAreConfigured() {
        assertThat(propsWithKey("k").isConfigured()).isTrue();
        assertThat(propsWithKey("real-key").isConfigured()).isTrue();
        assertThat(propsWithKey("mk_live_abcdefg1234567").isConfigured()).isTrue();
    }

    private static MeltwaterProperties propsWithKey(String apiKey) {
        return new MeltwaterProperties(null, apiKey, null, null, null, null);
    }
}
