package com.inception.volume.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/**
 * Request body for create/update of a provider configuration.
 */
public record ProviderRequest(
        @NotBlank @Pattern(regexp = "^[a-z0-9][a-z0-9_-]{1,30}$",
                message = "name must be lowercase alphanumeric/dash/underscore, 2-31 chars") String name,
        @NotBlank @Pattern(regexp = "^[a-z][a-z0-9_]{0,30}$",
                message = "providerType must be lowercase alphanumeric") String providerType,
        @NotBlank String sourceId,
        @NotEmpty List<@Pattern(regexp = "^[a-z]{1,8}$",
                message = "mediaType entries must be lowercase 1-8 letter codes") String> mediaTypes
) {}
