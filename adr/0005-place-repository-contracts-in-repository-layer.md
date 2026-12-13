# ADR 0005: Place repository contracts in the repository layer

- Status: accepted, supersedes ADR-0004
- Date: 2026-12-13
- Supersedes: ADR-0004

## Context

ADR 0004 establishes layer-first Java packages and service-owned contracts. The agreed refactor keeps layer-first organization but places both repository interfaces and their implementations under `repository`, while keeping services independent of concrete persistence and provider implementations.

## Decision

Organize Java responsibilities under `controller`, `service`, `repository`, and `domain`. Define repository contracts under `repository` and have services depend on those interfaces rather than JDBC implementations. Keep provider implementations separate from persistence and expose them through service-owned contracts. Enforce these dependency boundaries and interface behavior in automated verification.

## Consequences

- Repository interfaces and implementations are discoverable within the same layer; services explicitly depend on repository contracts.
- Architecture checks must distinguish contracts from implementations rather than prohibit all service-to-repository references.
- Feature behavior remains distributed across layer packages; Spring wiring and transactional semantics require regression coverage.
- Retaining service-owned repository ports was considered but does not match the requested repository placement.
