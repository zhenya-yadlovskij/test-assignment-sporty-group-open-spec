# Java Layered Architecture Specification

## Purpose

TBD — describe the Java layer-first package structure, dependency boundaries, semantics-preserving Lombok use, and behavior-compatibility requirements.

## Requirements

### Requirement: Layer-first Java structure
The handwritten Java application SHALL organize HTTP handling, use-case orchestration, persistence, and business concepts in top-level `controller`, `service`, `repository`, and `domain` packages respectively. External-provider implementations SHALL remain separate from database repositories and accessible through service-owned contracts.

#### Scenario: Maintainer locates a responsibility
- **GIVEN** a handwritten component has an HTTP, use-case, persistence, or domain responsibility
- **WHEN** a maintainer locates its source
- **THEN** it resides in the corresponding layer package, with feature subpackages where useful

### Requirement: Verified dependency boundaries
The normal automated build SHALL check that domain code does not depend on controller, service, repository, or provider implementations; controllers do not access repository or provider implementations directly; services do not depend on concrete persistence or provider implementations; and provider implementations use the service-owned provider contract rather than exposing provider-specific types to services.

#### Scenario: Prohibited dependency is introduced
- **GIVEN** a service directly imports the OpenF1 implementation
- **WHEN** normal automated verification runs
- **THEN** the architecture check fails

#### Scenario: Independent domain is preserved
- **GIVEN** a domain class imports a controller
- **WHEN** normal automated verification runs
- **THEN** the architecture check fails

### Requirement: Semantics-preserving Lombok adoption
The project SHALL use Lombok for eligible boilerplate across handwritten Java sources where generated behavior is equivalent. Generated OpenAPI sources, records where Lombok is redundant, and constructs whose behavior would change SHALL remain excluded. Clean Java 25 Maven builds SHALL run the necessary annotation processing.

#### Scenario: Eligible boilerplate is replaced
- **GIVEN** a handwritten class has boilerplate that Lombok can generate with equivalent behavior
- **WHEN** the class is refactored
- **THEN** Lombok replaces that boilerplate without changing its externally observable behavior

#### Scenario: Replacement would change behavior
- **GIVEN** a handwritten construct requires custom behavior that an available Lombok annotation would alter
- **WHEN** the construct is refactored
- **THEN** its explicit implementation remains intact

### Requirement: Existing service behavior remains compatible
The refactor SHALL preserve existing HTTP contracts, database schema, runtime configuration behavior, integration behavior, transaction semantics, and existing capability requirements.

#### Scenario: Existing service verification runs
- **GIVEN** the refactored application is built with its normal configuration
- **WHEN** existing contract, service, persistence, and integration tests run
- **THEN** their existing behavioral assertions continue to pass
