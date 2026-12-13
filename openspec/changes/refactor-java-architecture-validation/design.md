## Context

The current Java 25 Spring Boot 3.5.8 application uses OpenAPI-generated HTTP interfaces and models, JDBC repositories, and an isolated OpenF1 provider. Repository interfaces currently live in service packages; a source-level architecture test forbids services from importing any repository package. Validation spans a servlet filter, service methods, value objects, and a validator that performs repository and signed-quote checks. Bet placement performs some checks after acquiring transaction locks, including a replay check before quote validation.

The proposal and `java-layered-architecture` delta require reorganizing these responsibilities without changing behavior. ADR 0004 is the only accepted ADR among 0001–0004; none declares a supersession. Its service-owned contract convention needs revisiting for repository contracts. ADRs 0001–0003 are proposed historical context, not accepted commitments.

## Goals / Non-Goals

**Goals:**
- Make service and repository interfaces, implementations, exceptions, custom validators, and generated HTTP types discoverable at their agreed boundaries.
- Upgrade to the latest stable compatible Spring Boot and Jakarta Validation, preserve behavior, and document all Java code.
- Protect substitutability and dependency boundaries with automated checks.

**Non-Goals:**
- Change public HTTP contracts beyond the approved correction of the event-filter year minimum from 1950 to 1, database schema, deployment topology, or business rules.
- Replace authorization or race-sensitive transactional checks with pre-transaction validation.
- Introduce configuration YAML without a demonstrated need or commit secrets.

## Decisions

### Component boundaries

```mermaid
flowchart LR
    Client["API client"] --> API["Controllers and generated API interfaces"]
    API --> DTO["Generated HTTP DTOs"]
    API --> Service["Service interfaces and implementations"]
    Service --> Validation["Jakarta constraints and validators"]
    Service --> Repo["Repository interfaces"]
    JDBC["JDBC repository implementations"] -. implements .-> Repo
    JDBC --> DB[("PostgreSQL")]
    Service --> ProviderContract["F1 provider interface"]
    OpenF1Adapter["OpenF1 provider implementation"] -. implements .-> ProviderContract
    OpenF1Adapter --> OpenF1["OpenF1 API"]
```

The diagram represents components inside one application, with the database and provider external. Runtime injection connects interfaces to implementations.

Controllers map transport DTOs to service types. Service contracts and implementations reside under `service`, repository contracts and JDBC implementations under `repository`, application exceptions under `exceptions`, and custom validation rules and constraints under `utils.validator`. Provider contracts remain service-owned. Prefer feature subpackages and `impl` only where populated. Unlike the prior service-owned repository port convention, repository contracts become part of the repository package. Alternative: retain service-owned ports; rejected because the requested placement explicitly includes repository interfaces.

Generate endpoint interfaces in `controller.api` and models in `dto.generated` under Maven's generated-sources directory; never hand-edit generated files. Update the source guard to distinguish repository interfaces from implementations and explicitly prohibit service dependencies on generated HTTP types and provider implementations. Contract tests exercise documented preconditions, postconditions, errors, and transaction obligations for each implementation. Interfaces alone cannot establish substitutability.

### Validation and error compatibility

Express applicable shape and stateful rules as Jakarta constraints; keep custom annotations and `ConstraintValidator` implementations in `utils.validator`. Invoke validation explicitly at the existing boundary and phase where needed, using ordered groups or orchestration rather than relying on unspecified constraint evaluation order. Translate violations to existing error statuses and payloads. Keep unsupported and repeated query parameter checks at the HTTP boundary while locating their reusable rule in the validator package.

The user accepted narrow exceptions for validation intrinsic to domain value conversion and external-provider parsing. Keep these checks with their value-producing operations to preserve domain independence and avoid duplicate parsing. Authentication and signed-token verification remain security operations rather than reusable input validators.

Keep authorization ahead of any sensitive lookup, and keep transaction- and lock-dependent invariants inside their existing transaction. In particular preserve idempotent replay before quote validation and the balance check under lock. Alternative: validate every rule eagerly at the controller; rejected because it can change replay behavior, errors, security ordering, and concurrency semantics.

### Upgrade, documentation, and configuration

At implementation, verify the newest stable Spring Boot release, Jakarta Validation API, Java 25 compatibility, OpenAPI generator compatibility, and the managed provider matrix. Prefer Boot's managed provider over an unsupported override. Preserve environment-based configuration; introduce YAML only if a concrete non-secret configuration need justifies it.

Add JavaDocs to handwritten production and test types and members, including non-public ones. Customize OpenAPI templates or generation settings as needed for generated types and members; verify generated output after a clean build. Prefer `@RequiredArgsConstructor` only where the generated constructor preserves wiring and initialization; retain explicit constructors otherwise. Alternative: hand-edit generated sources or use Lombok indiscriminately; rejected because regeneration loses edits and constructor semantics can change.

## Risks / Trade-offs

- [Spring Boot major upgrade changes APIs or defaults] -> Verify dependencies and generated sources against Java 25; run clean contract, integration, and startup tests.
- [Stateful validation changes error precedence or exposes data] -> Characterize multi-error and authorization ordering before refactoring and test equivalent responses.
- [Validation moves outside a lock or breaks replay] -> Test concurrent placement and idempotent retries against PostgreSQL.
- [Generated JavaDocs are incomplete] -> Inspect and automatically check clean generated output; adapt templates rather than editing output.
- [Repository package contracts invert a prior convention] -> Supersede ADR 0004 with an explicit replacement, preserve provider isolation, and enforce interface-versus-implementation boundaries.

## Migration Plan

Capture baseline contract, validation, transaction, and architecture tests. Upgrade dependencies and generation with clean builds, then refactor packages, contracts, wiring, validation, and documentation in small tested increments. Run the full suite including PostgreSQL-backed concurrency and startup checks. No database migration or API change is intended; deploy using existing configuration. Roll back by redeploying the prior application build, retaining the existing database and secrets.

## Open Questions

- ADR 0004's service-owned repository contract placement must be superseded to reflect the agreed repository-owned interfaces; the ADR review will record the replacement.
- Exact compatible dependency versions and generator template changes must be verified at implementation time.
