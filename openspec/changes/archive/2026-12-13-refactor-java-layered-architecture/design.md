## Context

The Spring Boot Java 25 service currently uses `application`, `adapter`, and `domain` packages. HTTP controllers implement generated OpenAPI interfaces; application services use repository and provider contracts; JDBC and OpenF1 implement those contracts. Placement uses `TransactionTemplate` and PostgreSQL locking. Maven already declares Lombok as optional.

ADRs 0001–0003 are all proposed, with no supersession links; none is an accepted in-force constraint. Their OpenAPI-first contract, provider isolation, and transactional consistency decisions remain relevant and this design preserves them.

## Goals / Non-Goals

**Goals:** Layer-first discoverability, mechanically enforced dependencies, semantics-preserving Lombok adoption, and unchanged behavior.

**Non-Goals:** Changing public APIs, database migrations, business rules, configuration values, external integrations, or deployment topology; editing generated sources.

## Decisions

### Package organization and relationships

Use top-level `controller`, `service`, `repository`, and `domain`, with feature subpackages. Place external integrations in top-level `provider/openf1`, separate from repositories; retain normalized provider contracts and data in `service/provider`. Put repository interfaces in `service` feature packages and JDBC implementations in `repository`. Keep the application bootstrap and generated `http.generated` packages in their present roles; move HTTP filters, exception handlers, and Jackson configuration to `controller` subpackages. Move clock/configuration components to the layer whose behavior they configure, keeping scanning under the root application package.

```mermaid
flowchart LR
    Client[API client] --> Controller
    subgraph App[Java betting application]
        Controller[Controller layer] --> Service[Service layer]
        Service --> RepoContract[Repository contracts]
        RepoImpl[Repository layer: JDBC] --> RepoContract
        Service --> ProviderContract[Provider contract]
        ProviderImpl[OpenF1 integration] --> ProviderContract
        Service --> Domain[Domain layer]
        RepoImpl --> Domain
    end
    RepoImpl --> DB[(PostgreSQL)]
    ProviderImpl --> OpenF1[OpenF1 API]
```

- Components are packages within one deployable application, not separate services.
- Arrows represent compile-time dependencies; contracts belong to the service layer.
- Generated OpenAPI types and Spring configuration support the application but are omitted for clarity.
- Assumption: provider configuration can remain service-owned without leaking provider-specific implementation types.
- Open question: none affecting the depicted boundaries.

Controllers may depend on service contracts, domain values, and generated HTTP types, not repositories or provider implementations. Services may depend on domain and service-owned contracts, not controller, repository implementation, generated transport, or provider implementation packages. Repositories and providers may depend on service contracts and domain; neither may depend on controllers or the other's implementation. Domain must not depend on other application layers, generated HTTP types, or provider implementations. Bootstrap and narrowly scoped configuration wiring are excluded from layer rules only where necessary and named explicitly in architecture tests.

Alternative: keep the current ports-and-adapters naming. Rejected because the user chose conventional layer-first organization; retain interface-based inversion to avoid implementation coupling.

### Enforce boundaries

Add architecture tests to the normal Maven test lifecycle, checking dependencies and placements for handwritten production classes, with explicit narrow exclusions for generated code and the bootstrap. Include negative fixture cases proving forbidden dependencies fail, not merely a passing check against the current tree. Alternative: documentation-only rules, rejected because regressions would be easy to miss.

### Lombok

Inventory handwritten production and test classes; replace eligible constructors, accessors, logging, or other boilerplate only when equivalent in visibility, null handling, annotations, equality, string output, and initialization. Avoid blanket `@Data` and preserve explicit constructors where `@Value`, validation, initialization, or Spring injection semantics would change. Do not modify generated code or add redundant annotations to records. Configure an explicit Lombok annotation processor compatible with Java 25 and ensure any existing processors still run; verify the effective Lombok version and update if needed. Document IDE annotation processing. Alternative: blanket annotations everywhere, rejected because they can change API, equality, or expose secrets.

## Risks / Trade-offs

- [Moves break scanning, generated API linkage, or injection] -> Run clean builds, Spring startup and controller tests; preserve root scanning and parameter annotations.
- [Generated constructors change initialization or secrets appear in `toString`] -> Use narrow annotations and inspect behavioral equivalence; keep custom code when uncertain.
- [Transaction or lock semantics change] -> Preserve transaction boundaries and SQL and run PostgreSQL concurrency and replay tests.
- [Java 25 processor compatibility] -> Verify the effective dependency and processor configuration in clean local and container builds.
- [Overbroad architecture exclusions hide violations] -> Specify each exception and test representative forbidden dependencies.

## Migration Plan

Make package and Lombok changes incrementally with tests, then run clean Maven verification and relevant PostgreSQL-backed tests and build/start the existing deployment. No data migration is intended. Roll back by redeploying the prior application artifact; database and external contracts remain unchanged.

## Open Questions

None currently; no accepted in-force ADR requires supersession.
