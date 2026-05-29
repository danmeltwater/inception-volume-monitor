package com.inception.volume.collector.admin;

import com.inception.volume.collector.client.MeltwaterApiKeyResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Admin endpoint for hot-swapping the Meltwater API key without a jar restart.
 *
 * <p>Routes:
 * <ul>
 *   <li>GET    /api/v1/admin/meltwater-key — status + masked preview</li>
 *   <li>PUT    /api/v1/admin/meltwater-key — body {@code {"apiKey":"..."}} sets override</li>
 *   <li>DELETE /api/v1/admin/meltwater-key — clears override; falls back to env</li>
 * </ul>
 *
 * <p><b>Caveat:</b> the override is stored plaintext in postgres
 * ({@code app_setting}). Fine for local dev; production deployments should
 * front this with a secret manager and bind the admin endpoint to a private
 * network or place it behind an auth proxy.
 */
@RestController
@RequestMapping("/api/v1/admin")
public class MeltwaterAdminController {

    private static final Logger log = LoggerFactory.getLogger(MeltwaterAdminController.class);

    private final MeltwaterApiKeyResolver resolver;

    public MeltwaterAdminController(MeltwaterApiKeyResolver resolver) {
        this.resolver = resolver;
    }

    @GetMapping("/meltwater-key")
    public ResponseEntity<Map<String, Object>> status() {
        return ResponseEntity.ok(buildStatus());
    }

    @PutMapping("/meltwater-key")
    public ResponseEntity<Map<String, Object>> setKey(@RequestBody KeyBody body) {
        if (body == null || body.apiKey() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "apiKey is required");
        }
        try {
            resolver.setOverride(body.apiKey().trim());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        log.info("Admin set Meltwater API key override via API (source={})", resolver.source());
        return ResponseEntity.ok(buildStatus());
    }

    @DeleteMapping("/meltwater-key")
    public ResponseEntity<Map<String, Object>> clearKey() {
        resolver.clearOverride();
        log.info("Admin cleared Meltwater API key override via API (source={})", resolver.source());
        return ResponseEntity.ok(buildStatus());
    }

    private Map<String, Object> buildStatus() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("configured", resolver.isConfigured());
        m.put("source", resolver.source().name().toLowerCase(java.util.Locale.ROOT));
        m.put("preview", resolver.maskedPreview());
        Instant ts = resolver.overrideUpdatedAt().orElse(null);
        m.put("updatedAt", ts == null ? null : ts.toString());
        return m;
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleStatus(ResponseStatusException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", e.getReason());
        body.put("status", e.getStatusCode().value());
        return ResponseEntity.status(e.getStatusCode()).body(body);
    }

    public record KeyBody(String apiKey) {}
}
