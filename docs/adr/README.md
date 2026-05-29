# Architecture Decision Records

We use lightweight ADRs (Michael Nygard's format) to capture decisions whose
*why* is not obvious from the code. Each ADR has a number, a status, and three
sections: Context, Decision, Consequences.

ADRs are **append-only**. To reverse a decision, write a new ADR that
*supersedes* the old one and update the old one's status.

## Index

| #     | Title                                                              | Status   |
|-------|--------------------------------------------------------------------|----------|
| 0001  | [Record architecture decisions](0001-record-architecture-decisions.md) | Accepted |
| 0002  | [Top-Drops includes brand-new providers](0002-top-drops-includes-new-providers.md) | Accepted |
| 0003  | [90-day self-healing backfill with per-tuple cursor](0003-90-day-self-healing-backfill.md) | Accepted |
| 0004  | [Drop INCEPTION_ADMIN_TOKEN gate](0004-drop-admin-token-gate.md)   | Accepted |
| 0005  | [Admin-managed Meltwater API key + placeholder blacklist](0005-admin-managed-api-key.md) | Accepted |
| 0006  | [JDK 25 with preview features](0006-jdk-25-preview-features.md)    | Accepted |
