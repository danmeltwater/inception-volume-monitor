# 0006 — JDK 25 with preview features

- **Status:** Accepted
- **Date:** 2026-05

## Context

The project is compiled and run with `--enable-preview` against JDK 25 to use
upcoming language features (pattern matching extensions, virtual threads on
structured concurrency APIs). This produces class files at major version 69.

The development machine often has an older `java` first on `PATH` (e.g. system
Java 21 → class file 65). Running `nohup java --enable-preview -jar …` then
fails immediately with `UnsupportedClassVersionError` and a confusing message
about class file 69.0 vs runtime 65.0.

## Decision

- Maven pins the toolchain to JDK 25 with preview enabled in the parent POM.
- Every operational script and runbook **must** invoke
  `"$JAVA_HOME/bin/java"` explicitly, with `JAVA_HOME` set to the JDK 25
  install (Homebrew default on macOS:
  `/opt/homebrew/Cellar/openjdk/25.0.1/libexec/openjdk.jdk/Contents/Home`).
- Never rely on `java` resolving via `PATH` for ad-hoc restarts.

## Consequences

- One-time onboarding cost: developers install JDK 25 via Homebrew/SDKMAN and
  export `JAVA_HOME`.
- Containers and CI already use the JDK 25 base image, so this is purely a
  local-shell concern.
- When (not if) the OpenJDK Homebrew formula bumps minor versions, the
  documented `JAVA_HOME` path changes. Operational scripts should resolve it
  dynamically (`/opt/homebrew/opt/openjdk/libexec/openjdk.jdk/Contents/Home`
  via the `openjdk` symlink) rather than pin the patch version.
