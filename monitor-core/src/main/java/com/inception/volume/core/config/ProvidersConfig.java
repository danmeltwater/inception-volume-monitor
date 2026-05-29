package com.inception.volume.core.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "inception")
public record ProvidersConfig(@NotEmpty List<Provider> providers) {

    public record Provider(
            @NotBlank String name,
            @NotBlank String providerType,
            @NotBlank String sourceId,
            @NotEmpty List<String> mediaTypes
    ) {}
}
