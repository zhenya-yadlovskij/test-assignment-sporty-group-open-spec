## 1. Baseline and Guardrails

- [x] 1.1 Run the existing clean Maven test suite and record environment prerequisites and baseline failures.
- [x] 1.2 Add normal-lifecycle architecture checks for the design's layer and provider dependency rules, with narrow generated/bootstrap exclusions and negative fixtures.
- [x] 1.3 Verify the effective Lombok version supports Java 25 and configure explicit annotation processing without disabling other processors.

## 2. Layer Reorganization

- [x] 2.1 Move use-case services, contracts, normalized provider types, and related tests into feature-specific `service` packages; preserve constructor wiring and transactions.
- [x] 2.2 Move JDBC implementations and their tests into `repository` packages, preserving SQL, locks, and service-owned interfaces.
- [x] 2.3 Move HTTP controllers, filters, handlers, configuration, and tests into `controller` packages while retaining generated OpenAPI bindings.
- [x] 2.4 Move OpenF1 implementation and tests into `provider/openf1`; preserve the service-owned provider contract and configuration binding.
- [x] 2.5 Verify domain placement, Spring component discovery, package references, and the complete dependency matrix.

## 3. Lombok Adoption

- [x] 3.1 Inventory handwritten production and test classes and convert eligible boilerplate using narrow Lombok annotations; preserve custom constructors, injected values, initialization, equality, visibility, and secret handling.
- [x] 3.2 Leave generated code, redundant record annotations, and semantically unsafe replacements untouched; add focused tests where equivalence is not already covered.
- [x] 3.3 Document Java 25 Maven and IDE annotation-processing requirements.

## 4. Verification

- [x] 4.1 Run clean Maven verification including architecture checks and existing controller, service, provider, and contract tests without weakening assertions.
- [x] 4.2 Run PostgreSQL-backed migration, repository, transaction, concurrency, and end-to-end tests, documenting any unavailable prerequisites.
- [x] 4.3 Build and start the existing deployment and verify configuration, component scanning, generated API linkage, and startup behavior.
- [x] 4.4 Run `openspec validate refactor-java-layered-architecture --type change --strict` and resolve specification issues.
