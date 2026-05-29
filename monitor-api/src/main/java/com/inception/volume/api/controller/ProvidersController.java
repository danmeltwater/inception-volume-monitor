package com.inception.volume.api.controller;

import com.inception.volume.api.dto.ProviderRequest;
import com.inception.volume.core.config.ProviderRegistry;
import com.inception.volume.core.config.ProvidersConfig;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/providers")
public class ProvidersController {

    private final ProviderRegistry registry;

    public ProvidersController(ProviderRegistry registry) {
        this.registry = registry;
    }

    @GetMapping
    public List<ProvidersConfig.Provider> list() {
        return registry.all();
    }

    @GetMapping("/{name}")
    public ResponseEntity<ProvidersConfig.Provider> get(@PathVariable String name) {
        return registry.find(name)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody ProviderRequest req) {
        try {
            var saved = registry.create(new ProvidersConfig.Provider(
                    req.name(), req.providerType(), req.sourceId(), req.mediaTypes()));
            return ResponseEntity.status(HttpStatus.CREATED).body(saved);
        } catch (IllegalStateException dup) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(
                    java.util.Map.of("error", "duplicate", "message", dup.getMessage()));
        }
    }

    @PutMapping("/{name}")
    public ResponseEntity<?> update(@PathVariable String name, @Valid @RequestBody ProviderRequest req) {
        if (!name.equals(req.name())) {
            return ResponseEntity.badRequest().body(
                    java.util.Map.of("error", "name_mismatch",
                            "message", "path name and body name must match"));
        }
        try {
            return ResponseEntity.ok(registry.update(name, new ProvidersConfig.Provider(
                    req.name(), req.providerType(), req.sourceId(), req.mediaTypes())));
        } catch (IllegalArgumentException nf) {
            return ResponseEntity.notFound().build();
        }
    }

    @DeleteMapping("/{name}")
    public ResponseEntity<?> delete(@PathVariable String name) {
        try {
            registry.delete(name);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException nf) {
            return ResponseEntity.notFound().build();
        }
    }
}
