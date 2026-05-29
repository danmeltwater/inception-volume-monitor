package com.inception.volume.collector.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.concurrent.ThreadLocalRandom;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Thin client for the Meltwater Search API. Returns a single {@code totalCount}
 * for the requested provider/source/mediaType inside an indexingTime range.
 *
 * Translates HTTP 400 errorCode 2001 into a {@link TooManyDocumentsException}
 * so callers can split the range.
 */
@Component
public class MeltwaterSearchClient {

    private static final Logger log = LoggerFactory.getLogger(MeltwaterSearchClient.class);

    private final RestClient restClient;
    private final ObjectMapper mapper;
    private final MeltwaterProperties props;
    private final MeltwaterRateLimiter rateLimiter;
    private final MeltwaterApiKeyResolver keyResolver;

    public MeltwaterSearchClient(RestClient meltwaterRestClient,
                                 ObjectMapper mapper,
                                 MeltwaterProperties props,
                                 MeltwaterRateLimiter rateLimiter,
                                 MeltwaterApiKeyResolver keyResolver) {
        this.restClient = meltwaterRestClient;
        this.mapper = mapper;
        this.props = props;
        this.rateLimiter = rateLimiter;
        this.keyResolver = keyResolver;
    }

    /**
     * Startup banner so an operator can't miss a missing API key in the boot
     * log. Logged once at component init; runtime refusals happen in
     * {@link #countDocuments(SearchRequest)}.
     */
    @jakarta.annotation.PostConstruct
    void logApiKeyStatus() {
        if (!keyResolver.isConfigured()) {
            log.warn("******************************************************************");
            log.warn("* MELTWATER_API_KEY NOT CONFIGURED                                *");
            log.warn("* All outgoing Meltwater requests will be REFUSED at the client. *");
            log.warn("* Either set MELTWATER_API_KEY in the env, or POST a key to       *");
            log.warn("* /api/v1/admin/meltwater-key from the admin UI.                 *");
            log.warn("******************************************************************");
        } else {
            String k = keyResolver.effectiveKey();
            log.info("Meltwater API key configured (length={}, prefix={}…, source={})",
                    k.length(),
                    k.substring(0, Math.min(4, k.length())),
                    keyResolver.source());
        }
    }

    public long countDocuments(SearchRequest req) {
        if (!keyResolver.isConfigured()) {
            throw new MeltwaterApiKeyNotConfiguredException();
        }
        ObjectNode body = buildBody(req);
        return executeWithRateLimitRetry(body);
    }

    private long executeWithRateLimitRetry(ObjectNode body) {
        int maxAttempts = 5;
        long backoffMs = 500L;
        for (int attempt = 1; ; attempt++) {
            try {
                return executeOnce(body);
            } catch (HttpClientErrorException.TooManyRequests e) {
                if (attempt >= maxAttempts) {
                    log.warn("Meltwater 429 after {} attempts — giving up", attempt);
                    throw e;
                }
                long sleepMs = retryAfterMs(e.getResponseHeaders())
                        .orElse(backoffMs + ThreadLocalRandom.current().nextLong(0, backoffMs));
                log.warn("Meltwater 429 (attempt {}/{}), sleeping {} ms", attempt, maxAttempts, sleepMs);
                try {
                    Thread.sleep(sleepMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
                backoffMs = Math.min(backoffMs * 2, 16_000L);
            }
        }
    }

    private static java.util.Optional<Long> retryAfterMs(HttpHeaders headers) {
        if (headers == null) return java.util.Optional.empty();
        String h = headers.getFirst("Retry-After");
        if (h == null || h.isBlank()) return java.util.Optional.empty();
        try {
            return java.util.Optional.of(Long.parseLong(h.trim()) * 1000L);
        } catch (NumberFormatException nfe) {
            return java.util.Optional.empty();
        }
    }

    private long executeOnce(ObjectNode body) {
        try {
            rateLimiter.acquire();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while waiting for rate-limit slot", ie);
        }
        try {
            JsonNode response = restClient.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v1/search")
                            .queryParam("apikey", keyResolver.effectiveKey())
                            .build())
                    .header("X-Client-Name", props.clientName())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (request, resp) -> {
                        String responseBody = new String(resp.getBody().readAllBytes());
                        if (resp.getStatusCode().value() == 400 && responseBody.contains("2001")) {
                            throw new TooManyDocumentsException(responseBody);
                        }
                        throw HttpClientErrorException.create(
                                resp.getStatusCode(),
                                resp.getStatusText(),
                                resp.getHeaders(),
                                responseBody.getBytes(),
                                null);
                    })
                    .body(JsonNode.class);

            if (response == null) {
                throw new IllegalStateException("Empty response from Meltwater");
            }
            JsonNode count = response.path("views").path("docCount").path("totalCount");
            if (count.isMissingNode() || count.isNull()) {
                log.warn("Missing views.docCount.totalCount in response: {}", response);
                return 0L;
            }
            return count.asLong();
        } catch (TooManyDocumentsException e) {
            throw e;
        }
    }

    private ObjectNode buildBody(SearchRequest req) {
        Instant publishFrom = req.rangeEnd().minus(Duration.ofDays(props.lookbackDays()));
        Instant publishTo = req.rangeEnd();

        ObjectNode root = mapper.createObjectNode();
        ObjectNode query = root.putObject("query");
        query.put("type", "all");
        ArrayNode all = query.putArray("allQueries");

        all.add(termQuery("metaData.provider.type", req.providerType()));
        all.add(termQuery("metaData.source.id", req.sourceId()));
        all.add(termQuery("metaData.mediaType", req.mediaType()));
        all.add(rangeQuery("body.publishDate.date", publishFrom, publishTo));
        all.add(rangeQuery("metaData.indexingTime",
                req.rangeStart().truncatedTo(ChronoUnit.SECONDS),
                req.rangeEnd().truncatedTo(ChronoUnit.SECONDS)));

        root.putArray("overlayGroups").add("*");
        ObjectNode viewRequests = root.putObject("viewRequests");
        viewRequests.putObject("docCount").put("type", "count");

        return root;
    }

    private ObjectNode termQuery(String field, String value) {
        ObjectNode n = mapper.createObjectNode();
        n.put("field", field);
        n.put("value", value);
        n.put("type", "term");
        return n;
    }

    private ObjectNode rangeQuery(String field, Instant from, Instant to) {
        ObjectNode n = mapper.createObjectNode();
        n.put("type", "range");
        n.put("field", field);
        n.put("from", from.toString());
        n.put("to", to.toString());
        return n;
    }
}
