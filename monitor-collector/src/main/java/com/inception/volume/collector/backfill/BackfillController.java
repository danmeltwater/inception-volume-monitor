package com.inception.volume.collector.backfill;

import com.inception.volume.core.repo.BackfillCursorRepository;
import jakarta.validation.constraints.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/backfill")
public class BackfillController {

    private final BackfillService service;
    private final BackfillCursorRepository cursors;
    private final boolean schedulerEnabled;
    private final String schedulerCron;
    private final int schedulerLookbackDays;
    private final int schedulerMaxHoursPerTick;

    public BackfillController(BackfillService service,
                              BackfillCursorRepository cursors,
                              @Value("${inception.backfill.scheduler.enabled:true}")
                              boolean schedulerEnabled,
                              @Value("${inception.backfill.scheduler.cron:0 15 * * * *}")
                              String schedulerCron,
                              @Value("${inception.backfill.scheduler.lookbackDays:90}")
                              int schedulerLookbackDays,
                              @Value("${inception.backfill.scheduler.maxHoursPerTick:60}")
                              int schedulerMaxHoursPerTick) {
        this.service = service;
        this.cursors = cursors;
        this.schedulerEnabled = schedulerEnabled;
        this.schedulerCron = schedulerCron;
        this.schedulerLookbackDays = schedulerLookbackDays;
        this.schedulerMaxHoursPerTick = schedulerMaxHoursPerTick;
    }

    @PostMapping
    public ResponseEntity<?> trigger(@RequestParam @NotNull
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                     @RequestParam @NotNull
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                     @RequestParam(required = false) String provider,
                                     @RequestParam(required = false) String mediaType) {
        try {
            BackfillJobView view = service.schedule(from, to, provider, mediaType);
            return ResponseEntity.accepted().body(view);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(
                    Map.of("error", "invalid_range",
                            "message", e.getMessage(),
                            "maxHours", service.getMaxHours()));
        }
    }

    @GetMapping("/jobs")
    public List<BackfillJobView> jobs() {
        return service.recent();
    }

    @GetMapping("/jobs/{id}")
    public ResponseEntity<BackfillJobView> job(@PathVariable UUID id) {
        return service.find(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/cursors")
    public CursorsResponse cursors() {
        Instant generatedAt = Instant.now().truncatedTo(ChronoUnit.HOURS);
        List<CursorView> views = cursors.findAll().stream()
                .map(c -> {
                    long hoursBehind = Math.max(0L,
                            Duration.between(c.getLastCompletedHour(), generatedAt).toHours());
                    return new CursorView(
                            c.getKey().getProvider(),
                            c.getKey().getSourceId(),
                            c.getKey().getMediaType(),
                            c.getLastCompletedHour(),
                            c.getValidatedAt(),
                            c.getUpdatedAt(),
                            hoursBehind);
                })
                .sorted(Comparator.comparing(CursorView::provider)
                        .thenComparing(CursorView::mediaType)
                        .thenComparing(CursorView::sourceId))
                .toList();
        SchedulerConfigView cfg = new SchedulerConfigView(
                schedulerEnabled, schedulerCron, schedulerLookbackDays, schedulerMaxHoursPerTick);
        return new CursorsResponse(cfg, generatedAt, views);
    }
}
