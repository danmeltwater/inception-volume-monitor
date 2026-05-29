# 0001 — Record architecture decisions

- **Status:** Accepted
- **Date:** 2026-05

## Context

The codebase has accumulated several non-obvious design choices (top-drops
null handling, self-healing backfill cursor, ungated admin endpoint, JDK 25
preview features). Reviewers and future maintainers consistently asked "why was
this done this way" during PR review. README prose is the wrong place for that
— it bloats onboarding docs and gets stale.

## Decision

Adopt Michael Nygard-style Architecture Decision Records under
`docs/adr/NNNN-kebab-title.md`. Each record contains:

- **Status** (Proposed / Accepted / Superseded by NNNN / Deprecated).
- **Context** — what forces are in play.
- **Decision** — what we are doing.
- **Consequences** — what this makes easier and what it makes harder.

ADRs are append-only. If a decision is reversed, add a new ADR that supersedes
the old one rather than editing history.

## Consequences

- Onboarding is faster: a new contributor reads `docs/adr/` to understand the
  shape of the system before reading code.
- PR reviews can cite an ADR number instead of repeating arguments.
- Cost: each substantive design change needs an ADR (this is intentional — it
  forces explicit reasoning).
