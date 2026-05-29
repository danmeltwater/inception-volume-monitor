# monitor-alerts

Evaluates volume-drop rules every 15 minutes (cron `0 */15 * * * *`) and
dispatches notifications. Dedup state lives in the `alert_state` table.

## Rules

All rules iterate every configured `(provider, sourceId, mediaType)` tuple.

| Rule              | Severity | Default fires when…                                                                                                              |
|-------------------|----------|----------------------------------------------------------------------------------------------------------------------------------|
| `hourly_drop_pct` | HIGH     | most recent hour bucket < `(1 - hourlyDropThreshold)` × same-hour-previous-day. Default threshold `0.5` (50%).                   |
| `daily_drop_pct`  | MEDIUM   | today's running total at the current hour-of-day < `(1 - dailyDropThreshold)` × 7-day rolling average of that cumulative. Default `0.4` (40%). |
| `sustained_low`   | CRITICAL | `sustainedLowHours` consecutive hours each below `sustainedLowThreshold` × same-hour-yesterday. Default 3 hours @ 60%.           |

Per-provider overrides under `inception.alerts.overrides`, keyed by
`"provider"` (broad) or `"provider|sourceId|mediaType"` (narrow). Narrow wins.

```yaml
inception:
  alerts:
    enabled: true
    cooldown: PT1H
    hourly-drop-threshold: 0.5
    daily-drop-threshold: 0.4
    sustained-low-threshold: 0.6
    sustained-low-hours: 3
    overrides:
      "youtube":
        hourly-drop-threshold: 0.7
      "facebook|social:facebook|cm":
        sustained-low-hours: 6
```

## Dispatchers

`AlertDispatcher` is an interface; both implementations are wired by default:

| Dispatcher                  | Config                                  | Notes                                  |
|-----------------------------|-----------------------------------------|----------------------------------------|
| `SlackAlertDispatcher`      | `inception.alerts.slack.webhook-url`    | Posts a formatted block; no-op if URL blank |
| `GenericWebhookDispatcher`  | `inception.alerts.webhook.url`          | POSTs `AlertEvent` JSON; no-op if URL blank |

Add a new dispatcher by implementing `AlertDispatcher` and registering it as a
Spring bean.

## Dedup

`AlertEvaluationJob` looks up the alert key
(`"<rule>:<provider>:<sourceId>:<mediaType>"`) in `alert_state`. If an open
alert exists and `last_notified_at` is within `cooldown`, the dispatchers are
skipped. On fire, `opened_at` / `last_notified_at` are upserted.

A future evaluation that finds the condition no longer true sets
`resolved_at`.

## Metric

- `inception_alerts_fired_total{severity, provider}` (counter)

## Tests

- `AlertRuleEvaluatorTest` — synthesises a sparse `volume_hourly` set and
  asserts `hourly_drop_pct` fires with the expected severity / key.
