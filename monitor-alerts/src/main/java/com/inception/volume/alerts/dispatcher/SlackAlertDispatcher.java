package com.inception.volume.alerts.dispatcher;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inception.volume.alerts.config.AlertProperties;
import com.inception.volume.alerts.rule.AlertEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.Map;

@Component
public class SlackAlertDispatcher implements AlertDispatcher {

    private static final Logger log = LoggerFactory.getLogger(SlackAlertDispatcher.class);

    private final AlertProperties props;
    private final RestClient http;
    private final ObjectMapper mapper;

    public SlackAlertDispatcher(AlertProperties props, ObjectMapper mapper) {
        this.props = props;
        this.mapper = mapper;
        this.http = RestClient.create();
    }

    @Override
    public void dispatch(AlertEvent event) {
        AlertProperties.Slack slack = props.slack();
        if (slack == null || !slack.enabled() || slack.webhookUrl() == null) {
            log.debug("Slack disabled, skipping dispatch for {}", event.key());
            return;
        }
        Map<String, Object> payload = new HashMap<>();
        payload.put("text", format(event));
        if (slack.channel() != null) payload.put("channel", slack.channel());
        try {
            http.post()
                    .uri(slack.webhookUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(mapper.writeValueAsString(payload))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Slack dispatch failed for {}: {}", event.key(), e.toString());
        }
    }

    private String format(AlertEvent e) {
        return "[%s] %s/%s/%s — %s (%s)"
                .formatted(e.severity(), e.provider(), e.source(), e.mediaType(),
                           e.message(), e.hourBucket());
    }
}
