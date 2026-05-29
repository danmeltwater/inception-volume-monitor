package com.inception.volume.alerts.scheduler;

import com.inception.volume.alerts.config.AlertProperties;
import com.inception.volume.alerts.dispatcher.AlertDispatcher;
import com.inception.volume.alerts.rule.AlertEvent;
import com.inception.volume.alerts.rule.AlertRuleEvaluator;
import com.inception.volume.core.domain.AlertState;
import com.inception.volume.core.repo.AlertStateRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Runs every 15 minutes; evaluates rules, de-duplicates via alert_state, dispatches.
 */
@Component
public class AlertEvaluationJob {

    private static final Logger log = LoggerFactory.getLogger(AlertEvaluationJob.class);

    private final AlertRuleEvaluator evaluator;
    private final AlertStateRepository stateRepo;
    private final List<AlertDispatcher> dispatchers;
    private final AlertProperties props;
    private final MeterRegistry meters;

    public AlertEvaluationJob(AlertRuleEvaluator evaluator,
                              AlertStateRepository stateRepo,
                              List<AlertDispatcher> dispatchers,
                              AlertProperties props,
                              MeterRegistry meters) {
        this.evaluator = evaluator;
        this.stateRepo = stateRepo;
        this.dispatchers = dispatchers;
        this.props = props;
        this.meters = meters;
    }

    @Scheduled(cron = "${inception.alerts.cron:0 */15 * * * *}")
    @Transactional
    public void run() {
        if (!props.enabled()) return;
        Instant now = Instant.now();
        List<AlertEvent> events = evaluator.evaluate(now);
        log.info("Alert evaluation produced {} candidate events", events.size());
        Duration cooldown = props.cooldown() != null ? props.cooldown() : Duration.ofHours(1);

        for (AlertEvent ev : events) {
            Optional<AlertState> existing = stateRepo.findByAlertKey(ev.key());
            if (existing.isPresent()
                    && existing.get().getResolvedAt() == null
                    && existing.get().getLastNotifiedAt() != null
                    && Duration.between(existing.get().getLastNotifiedAt(), now).compareTo(cooldown) < 0) {
                log.debug("Suppressing {} (cooldown)", ev.key());
                continue;
            }
            AlertState state = existing.orElseGet(() ->
                    new AlertState(ev.key(), ev.severity().name(), now));
            state.setSeverity(ev.severity().name());
            state.setLastNotifiedAt(now);
            state.setResolvedAt(null);
            stateRepo.save(state);

            for (AlertDispatcher d : dispatchers) {
                d.dispatch(ev);
            }
            Counter.builder("inception_alerts_fired_total")
                    .tags(Tags.of("severity", ev.severity().name(), "provider", ev.provider()))
                    .register(meters)
                    .increment();
        }
    }
}
