## Why

The Java application's current package structure and dependency rules make validation, contracts, and implementation boundaries harder to locate and evolve. Generated OpenAPI types also need a clear home so HTTP-facing code remains separate from business services.

## What Changes

- Place reusable custom validation rules and validators under `utils.validator`, and application-defined exceptions under `exceptions`. Use Jakarta Validation constraints for applicable input and stateful validation without moving authorization or replacing transactionally necessary checks. Validation intrinsic to domain value conversion or external-provider parsing may remain with those operations to avoid duplicate parsing and preserve domain independence.
- Place repository interfaces and implementations under `repository`, and service interfaces and implementations under `service`. Update the existing service-owned repository contract convention and architecture checks to permit dependencies on repository interfaces, but not concrete persistence implementations. Preserve provider isolation and domain independence.
- Define interface contracts and verify that implementations preserve their preconditions, postconditions, error behavior, and relevant transactional guarantees. Use Lombok `@RequiredArgsConstructor` where injection and initialization semantics remain equivalent.
- Generate OpenAPI models in `dto.generated` and endpoint interfaces in `controller.api`, with generated sources under `target`. Keep generated HTTP types out of service dependencies.
- Add JavaDocs throughout handwritten production and test code and generated Java types and members. Verify generated output, using generator customization if necessary. Remove empty source directories.
- Upgrade to the latest stable compatible Spring Boot release and Jakarta Validation API, preferring Spring Boot's managed validation provider. Verify the available versions and compatibility during implementation.
- Preserve HTTP status codes and error payloads, validation and authorization ordering, database and runtime configuration behavior, integration behavior, and transactional and concurrency guarantees. Do not add application YAML unless it serves a demonstrated configuration need.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `java-layered-architecture`: Revise package, contract, dependency, generated-code, validation, and documentation requirements while preserving behavior and provider isolation.

## Impact

The change affects Java production and test packages, architectural checks, OpenAPI generation, Maven dependencies, and generated sources. The Spring Boot major-version upgrade may require compatibility changes. The user authorized correcting the OpenAPI year minimum from 1950 to 1 to match existing catalog behavior; other public API and runtime behavior remains unchanged.
