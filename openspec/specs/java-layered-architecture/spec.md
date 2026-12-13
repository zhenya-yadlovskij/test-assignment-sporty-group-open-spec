# Java Layered Architecture Specification

## Purpose

TBD — describe the Java layer-first package structure, dependency boundaries, semantics-preserving Lombok use, and behavior-compatibility requirements.

## Requirements

### Requirement: Layer-first Java structure
The handwritten Java application SHALL organize HTTP handling, use cases, persistence, and business concepts under `controller`, `service`, `repository`, and `domain`, respectively. Service and repository interfaces and implementations SHALL reside in their respective layer packages. Application-defined exceptions SHALL reside under `exceptions`. External providers SHALL remain separate from repositories and accessible through service-owned contracts.

#### Scenario: Maintainer locates a responsibility
- **GIVEN** a handwritten component has an HTTP, use-case, persistence, or domain responsibility
- **WHEN** a maintainer locates its source
- **THEN** it resides in the corresponding layer package, with feature subpackages where useful

#### Scenario: Maintainer locates an application exception
- **WHEN** a maintainer locates an application-defined exception
- **THEN** it resides under `exceptions`

### Requirement: Verified dependency boundaries
The normal automated build SHALL enforce layer independence and prohibit direct dependencies on concrete persistence and provider implementations across service and controller boundaries. Services SHALL NOT depend on generated HTTP types. Providers SHALL use service-owned contracts without exposing provider-specific types to services. Service and repository implementations SHALL honor interface preconditions, postconditions, error behavior, and applicable transactional guarantees.

#### Scenario: Prohibited dependency is introduced
- **GIVEN** a service directly imports the OpenF1 implementation
- **WHEN** normal automated verification runs
- **THEN** the architecture check fails

#### Scenario: Independent domain is preserved
- **GIVEN** a domain class imports a controller
- **WHEN** normal automated verification runs
- **THEN** the architecture check fails

#### Scenario: Service uses a concrete repository
- **GIVEN** a service directly depends on a JDBC repository implementation
- **WHEN** normal automated verification runs
- **THEN** the architecture check fails

#### Scenario: Repository implementation is substituted
- **GIVEN** an implementation of a repository interface
- **WHEN** its interface contract tests run
- **THEN** it satisfies the documented preconditions, postconditions, errors, and transaction guarantees applicable to that contract

### Requirement: Semantics-preserving Lombok adoption
The project SHALL use Lombok for eligible boilerplate across handwritten Java sources where generated behavior is equivalent, including `@RequiredArgsConstructor` where injection and initialization semantics are preserved. Generated OpenAPI sources, records where Lombok is redundant, and constructs whose behavior would change SHALL remain excluded. Clean Java 25 Maven builds SHALL run the necessary annotation processing.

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

### Requirement: Jakarta validation placement and behavior
The application SHALL use Jakarta Validation for applicable input and stateful validation. Custom constraints, validators, and reusable rules SHALL reside under `utils.validator`. Intrinsic domain conversion and provider parsing checks SHALL remain with those operations when separation would duplicate parsing or weaken domain independence. Authorization and atomic checks SHALL remain at their appropriate boundaries. Existing validation order and HTTP errors SHALL be preserved.

#### Scenario: An invalid request is submitted
- **GIVEN** a request violates an existing input rule
- **WHEN** the request is validated
- **THEN** it receives the same status and error payload as before the refactor

#### Scenario: Concurrent bets compete for funds
- **GIVEN** concurrent bets would together exceed a user's balance
- **WHEN** the bets are processed
- **THEN** the transactional balance check prevents overspending

### Requirement: Generated API package boundaries
OpenAPI-generated endpoint interfaces SHALL use `com.sportygroup.f1betting.controller.api` and generated transport models SHALL use `com.sportygroup.f1betting.dto.generated`. Generated files SHALL remain build output and services SHALL NOT depend on those generated types.

#### Scenario: Generated sources are rebuilt
- **WHEN** a clean build generates the OpenAPI sources
- **THEN** their packages match the endpoint and transport model boundaries
- **AND** service code does not depend on generated HTTP types

### Requirement: Java documentation coverage
Handwritten production and test Java types and members, and generated Java types and members, SHALL have JavaDocs. Generated output SHALL be verified after a clean generation rather than modified by hand.

#### Scenario: Documentation is checked after regeneration
- **WHEN** production, test, and generated Java sources are checked
- **THEN** their types and members have JavaDocs

### Requirement: Current compatible framework and validation API
The implementation SHALL select the latest stable compatible Spring Boot release and Jakarta Validation API available at implementation time, preferring Spring Boot-managed validation dependencies. It SHALL retain Java 25 compatibility and existing runtime configuration behavior.

#### Scenario: Dependency upgrade is verified
- **WHEN** the clean application build and compatibility tests run with the selected versions
- **THEN** validation, runtime configuration, and existing integration behavior remain compatible

### Requirement: Remove empty source directories
The refactor SHALL remove empty application and test source directories without deleting nonempty or user-owned content.

#### Scenario: Maintainer inspects source directories
- **WHEN** the refactor is complete
- **THEN** no empty application or test source directories remain
