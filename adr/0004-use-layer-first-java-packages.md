# ADR 0004: Use layer-first Java packages

- Status: accepted
- Date: 2026-12-13

## Context

The Java service currently separates application and adapter packages. The chosen convention organizes code by controller, service, repository, and domain responsibilities, while existing behavior and isolation of external providers must remain intact.

## Decision

Organize handwritten Java code in top-level layer packages, with provider implementations separate from persistence. Services depend on service-owned contracts rather than concrete JDBC or external-provider implementations. Enforce the layer boundaries during normal automated verification.

## Consequences

- Responsibilities are discoverable by layer and forbidden dependencies can fail the build.
- Contracts and provider implementations require explicit placement and maintained architecture checks.
- Feature behavior spans packages; the refactor must preserve Spring wiring and transactional behavior.
- Keeping the existing ports-and-adapters naming was considered but does not match the selected layer-first convention.
