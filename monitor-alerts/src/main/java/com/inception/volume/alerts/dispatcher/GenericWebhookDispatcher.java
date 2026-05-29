package com.inception.volume.alerts.dispatcher;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inception.volume.alerts.config.AlertProperties;
import com.inception.volume.alerts.rule.AlertEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
public class GenericWebhookDispatcher implements AlertDispatcher {

    private static final Logger log = LoggerFactory.getLogger(GenericWebhookDispatcher.class);

    private final AlertProperties props;
    private final ObjectMapper mapper;
    private final RestClient http;

    public GenericWebhookDispatcher(AlertProperties props, ObjectMapper mapper) {
        this.props = props;
        this.mapper = mapper;
        this.http = RestClient.create();
    }

    @Override
    public void dispatch(AlertEvent event) {
        AlertProperties.Webhook w = props.webhook();
        if (w == null || !w.enabled() || w.url() == null) return;
        try {
            var spec = http.post().uri(w.url()).contentType(MediaType.APPLICATION_JSON);
            if (w.headers() != null) {
                for (String h : w.headers()) {
                    int idx = h.indexOf(':');
                    if (idx > 0) spec = spec.header(h.substring(0, idx).trim(), h.substring(idx + 1).trim());
                }
            }
            String body = mapper.writeValueAsString(Map.of(
                    "key", event.key(),
                    "severity", event.severity().name(),
                    "provider", event.provider(),
                    "source", event.source(),
                    "mediaType", event.mediaType(),
                    "hourBucket", event.hourBucket().toString(),
                    "rule", event.rule(),
                    "message", event.message(),
                    "observed", event.observed(),
                    "baseline", event.baseline()
            ));
            spec.body(body).retrieve().toBodilessEntity();
        } catch (Exception e) {
            log.warn("Webhook dispatch failed for {}: {}", event.key(), e.toString());
        }
    }
}
