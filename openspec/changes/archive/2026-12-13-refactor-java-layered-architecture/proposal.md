## Why

The Java service currently separates application and adapter concerns but does not follow the conventional layer-first organization chosen for the project. A consistent structure and verified dependency boundaries will make responsibilities easier to locate and maintain without changing service behavior.

## What Changes

- Organize production code under top-level `controller`, `service`, `repository`, and `domain` packages, with feature subpackages where useful.
- Place HTTP handling in controllers, use-case orchestration and its contracts in services, and JDBC implementations in repositories; retain a distinct location for external-provider integration, resolved in the design.
- Define and automatically verify allowed and prohibited dependencies between layers in the normal build, including isolation of the F1 provider behind a service-owned contract, consistent with proposed ADR 0002.
- Apply Lombok across eligible handwritten Java code where it replaces boilerplate without changing semantics; exclude generated sources, records where redundant, and code requiring explicit behavior.
- Preserve HTTP contracts, database schema, configuration behavior, integrations, transaction semantics, and existing business requirements. Update package references, tests, and supporting documentation as needed without weakening behavioral assertions.

## Capabilities

### New Capabilities

- `java-layered-architecture`: Defines the Java package organization and verifiable layer and provider dependency boundaries.

### Modified Capabilities

None. Existing business and operational capability requirements remain unchanged.

## Impact

- Java production and test packages, imports, and supporting documentation.
- Normal automated verification gains architecture checks; existing behavioral tests remain applicable.
- Maven already declares Lombok; verify Java 25 compatibility and annotation processing for clean builds and development tooling.
- Package-sensitive component discovery, dependency injection, generated OpenAPI references, configuration references, and transaction management require verification. Public API contracts, database migrations, and integration behavior remain compatible.
