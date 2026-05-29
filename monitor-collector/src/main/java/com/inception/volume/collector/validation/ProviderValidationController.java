package com.inception.volume.collector.validation;

import com.inception.volume.collector.client.MeltwaterSearchClient;
import com.inception.volume.collector.client.SearchRequest;
import com.inception.volume.collector.client.TooManyDocumentsException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Pre-flight check that a (providerType, sourceId, mediaTypes) tuple actually returns
 * documents from Meltwater. Used by the admin UI to avoid silently configuring a
 * provider that the hourly collector will record as a stream of zeros.
 *
 * The endpoint queries each mediaType over the last 24 full hours and reports the
 * per-mediaType count. It does not write to the volume_hourly table.
 */
@RestController
@RequestMapping("/api/v1/providers/validate")
public class ProviderValidationController {

    private static final Logger log = LoggerFactory.getLogger(ProviderValidationController.class);

    private final MeltwaterSearchClient client;

    public ProviderValidationController(MeltwaterSearchClient client) {
        this.client = client;
    }

    @PostMapping
    public ProviderValidationResponse validate(@Valid @RequestBody ProviderValidationRequest req) {
        Instant end = Instant.now().truncatedTo(ChronoUnit.HOURS);
        Instant start = end.minus(24, ChronoUnit.HOURS);

        List<MediaTypeResult> perMedia = new ArrayList<>();
        long total = 0;
        boolean anyExceeds = false;

        for (String mt : req.mediaTypes()) {
            try {
                long c = client.countDocuments(
                        new SearchRequest(req.providerType(), req.sourceId(), mt, start, end));
                perMedia.add(new MediaTypeResult(mt, c, false, null));
                total += c;
            } catch (TooManyDocumentsException e) {
                // Meltwater says "too many" for one 24h bucket — that's a strong "yes, data exists" signal.
                perMedia.add(new MediaTypeResult(mt, -1, true, null));
                anyExceeds = true;
            } catch (RuntimeException e) {
                log.warn("Validation call failed for providerType={} sourceId={} mediaType={}: {}",
                        req.providerType(), req.sourceId(), mt, e.toString());
                perMedia.add(new MediaTypeResult(mt, 0, false, summarise(e)));
            }
        }

        boolean ok = total > 0 || anyExceeds;
        String error = perMedia.stream().anyMatch(r -> r.error() != null)
                ? "One or more media types failed — see per-media error."
                : null;

        return new ProviderValidationResponse(ok, total, perMedia, start, end, error);
    }

    private static String summarise(Throwable t) {
        String msg = t.getMessage();
        if (msg == null || msg.isBlank()) return t.getClass().getSimpleName();
        return msg.length() > 240 ? msg.substring(0, 240) + "…" : msg;
    }

    public record ProviderValidationRequest(
            @NotBlank @Pattern(regexp = "^[a-z][a-z0-9_]{0,30}$",
                    message = "providerType must be lowercase alphanumeric") String providerType,
            @NotBlank String sourceId,
            @NotEmpty List<@Pattern(regexp = "^[a-z]{1,8}$",
                    message = "mediaType entries must be lowercase 1-8 letter codes") String> mediaTypes
    ) {}

    public record MediaTypeResult(
            String mediaType,
            long count,
            boolean exceedsLimit,
            String error
    ) {}

    public record ProviderValidationResponse(
            boolean ok,
            long totalCount,
            List<MediaTypeResult> mediaTypes,
            Instant rangeFrom,
            Instant rangeTo,
            String error
    ) {}
}
