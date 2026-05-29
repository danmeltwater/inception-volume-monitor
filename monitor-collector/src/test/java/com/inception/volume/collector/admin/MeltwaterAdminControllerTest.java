package com.inception.volume.collector.admin;

import com.inception.volume.collector.client.MeltwaterApiKeyResolver;
import com.inception.volume.collector.client.MeltwaterProperties;
import com.inception.volume.core.repo.AppSettingRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MeltwaterAdminControllerTest {

    private static MeltwaterApiKeyResolver resolverFor(String envKey) {
        AppSettingRepository repo = mock(AppSettingRepository.class);
        when(repo.findById(MeltwaterApiKeyResolver.SETTING_KEY)).thenReturn(Optional.empty());
        return new MeltwaterApiKeyResolver(
                new MeltwaterProperties(null, envKey, null, null, null, null), repo);
    }

    @Test
    void getReturnsStatus() {
        MeltwaterApiKeyResolver resolver = resolverFor("env-real-key-xyz");
        MeltwaterAdminController c = new MeltwaterAdminController(resolver);

        ResponseEntity<Map<String, Object>> r = c.status();
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody()).containsEntry("configured", true)
                .containsEntry("source", "env");
        assertThat(r.getBody().get("preview")).isEqualTo("env-…z");
    }

    @Test
    void getReturnsNotConfiguredWhenEnvBlank() {
        MeltwaterAdminController c = new MeltwaterAdminController(resolverFor(""));

        ResponseEntity<Map<String, Object>> r = c.status();
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody()).containsEntry("configured", false)
                .containsEntry("source", "none");
    }

    @Test
    void putSetsOverride() {
        MeltwaterApiKeyResolver resolver = resolverFor("");
        MeltwaterAdminController c = new MeltwaterAdminController(resolver);

        ResponseEntity<Map<String, Object>> r = c.setKey(
                new MeltwaterAdminController.KeyBody("brand-new-real-key"));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody()).containsEntry("configured", true)
                .containsEntry("source", "override");
        assertThat(resolver.effectiveKey()).isEqualTo("brand-new-real-key");
    }

    @Test
    void putRejectsPlaceholderWith400() {
        MeltwaterAdminController c = new MeltwaterAdminController(resolverFor(""));

        ResponseEntity<Map<String, Object>> r = c.handleStatus(catchStatus(() ->
                c.setKey(new MeltwaterAdminController.KeyBody("dummy-foo"))));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void putRejectsMissingBodyWith400() {
        MeltwaterAdminController c = new MeltwaterAdminController(resolverFor(""));

        ResponseEntity<Map<String, Object>> r = c.handleStatus(catchStatus(() ->
                c.setKey(new MeltwaterAdminController.KeyBody(null))));
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void deleteClearsOverride() {
        MeltwaterApiKeyResolver resolver = resolverFor("env-real-key-xyz");
        MeltwaterAdminController c = new MeltwaterAdminController(resolver);
        c.setKey(new MeltwaterAdminController.KeyBody("override-key"));
        assertThat(resolver.source()).isEqualTo(MeltwaterApiKeyResolver.Source.OVERRIDE);

        ResponseEntity<Map<String, Object>> r = c.clearKey();
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody()).containsEntry("source", "env");
        assertThat(resolver.effectiveKey()).isEqualTo("env-real-key-xyz");
    }

    private static ResponseStatusException catchStatus(Runnable r) {
        try {
            r.run();
            throw new AssertionError("expected ResponseStatusException");
        } catch (ResponseStatusException e) {
            return e;
        }
    }
}
