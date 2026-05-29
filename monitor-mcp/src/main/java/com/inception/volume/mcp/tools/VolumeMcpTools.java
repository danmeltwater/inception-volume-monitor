package com.inception.volume.mcp.tools;

import com.inception.volume.api.dto.TopDrop;
import com.inception.volume.api.dto.VolumeDelta;
import com.inception.volume.api.dto.VolumeSeries;
import com.inception.volume.api.service.VolumeQueryService;
import com.inception.volume.core.config.ProvidersConfig;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Spring AI MCP tool surface. These methods are auto-discovered by the
 * spring-ai-starter-mcp-server-webmvc starter via @Tool.
 *
 * describeIncident produces a templated written summary so a calling LLM has
 * structured context — there is no LLM call inside the tool.
 */
@Component
public class VolumeMcpTools {

    private final VolumeQueryService service;

    public VolumeMcpTools(VolumeQueryService service) {
        this.service = service;
    }

    @Tool(name = "getVolume",
          description = "Get aggregated volume time series for an optional provider/source/mediaType "
                  + "and a [from, to] range with granularity hour|day|week|month.")
    public VolumeSeries getVolume(
            @ToolParam(description = "Provider name (optional)", required = false) String provider,
            @ToolParam(description = "Source id e.g. social:youtube (optional)", required = false) String source,
            @ToolParam(description = "Media type e.g. vi|cm (optional)", required = false) String mediaType,
            @ToolParam(description = "ISO-8601 start instant (inclusive)") String from,
            @ToolParam(description = "ISO-8601 end instant (exclusive)") String to,
            @ToolParam(description = "Granularity: hour|day|week|month") String granularity) {
        return service.series(provider, source, mediaType,
                Instant.parse(from), Instant.parse(to), granularity);
    }

    @Tool(name = "getDelta",
          description = "Get delta between current window and a baseline window (previous|same_day_last_week).")
    public VolumeDelta getDelta(
            @ToolParam(description = "Provider name (optional)", required = false) String provider,
            @ToolParam(description = "Source id (optional)", required = false) String source,
            @ToolParam(description = "Media type (optional)", required = false) String mediaType,
            @ToolParam(description = "Window: 1h|24h|7d|30d") String window,
            @ToolParam(description = "Baseline: previous|same_day_last_week") String compareTo) {
        return service.delta(provider, source, mediaType, window, compareTo);
    }

    @Tool(name = "getTopDrops",
          description = "Top N (provider, source, mediaType) tuples with the largest period-over-period drop.")
    public List<TopDrop> getTopDrops(
            @ToolParam(description = "Window: 1h|24h|7d|30d") String window,
            @ToolParam(description = "Max rows to return") int limit) {
        return service.topDrops(window, limit);
    }

    @Tool(name = "listProviders",
          description = "List configured providers and their (source, mediaType) tuples.")
    public List<ProvidersConfig.Provider> listProviders() {
        return service.listProviders();
    }

    @Tool(name = "describeIncident",
          description = "Produce a templated written summary of a volume incident over [from, to] "
                  + "for the given provider/source. No LLM call inside the tool.")
    public String describeIncident(
            @ToolParam(description = "Provider name") String provider,
            @ToolParam(description = "Source id") String source,
            @ToolParam(description = "ISO-8601 incident start") String from,
            @ToolParam(description = "ISO-8601 incident end") String to) {
        Instant f = Instant.parse(from);
        Instant t = Instant.parse(to);
        VolumeSeries series = service.series(provider, source, null, f, t, "hour");
        long durationHours = Math.max(1, Duration.between(f, t).toHours());

        Instant baselineFrom = f.minus(7, ChronoUnit.DAYS);
        Instant baselineTo = t.minus(7, ChronoUnit.DAYS);
        VolumeSeries baseline = service.series(provider, source, null, baselineFrom, baselineTo, "hour");

        double drop = baseline.total() == 0 ? 0.0
                : ((double) (baseline.total() - series.total())) / baseline.total();
        long avgPerHour = series.total() / durationHours;
        long avgPerHourBaseline = baseline.total() / durationHours;

        return """
               Incident summary for provider=%s source=%s
               Window: %s -> %s (%d hours)
               Observed total: %d (avg %d/hr)
               Same window 7 days earlier: %d (avg %d/hr)
               Approximate drop vs week-ago baseline: %.1f%%
               Hourly buckets observed: %d
               """.formatted(provider, source, f, t, durationHours,
                       series.total(), avgPerHour,
                       baseline.total(), avgPerHourBaseline,
                       drop * 100, series.points().size());
    }
}
