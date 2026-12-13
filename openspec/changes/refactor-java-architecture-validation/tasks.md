## 1. Baseline and compatibility

- [ ] 1.1 Characterize existing HTTP status codes, error payloads, validation and authorization precedence, including unsupported and repeated query parameters.
- [ ] 1.2 Add PostgreSQL-backed regression coverage for idempotent replay, concurrent bets, locking, balances, and settlement behavior.
- [ ] 1.3 Verify the latest stable compatible Spring Boot and Jakarta Validation versions, managed provider, Java 25, and OpenAPI generator compatibility; record the selected versions.

## 2. Framework and generated HTTP boundary

- [ ] 2.1 Upgrade Spring Boot and managed validation dependencies, resolve compatibility changes, and verify clean build and environment-based startup behavior.
- [ ] 2.2 Change OpenAPI generation packages to `controller.api` and `dto.generated`, update controller imports and mappings, and verify the unchanged HTTP contract.
- [ ] 2.3 Customize generation as necessary and verify JavaDocs on generated types and members after clean regeneration.

## 3. Architectural boundaries

- [ ] 3.1 Move repository interfaces into feature packages under `repository`, retain JDBC implementations under that layer, and update consumers and Spring wiring.
- [ ] 3.2 Extract service interfaces and implementations under `service`, update controller injection, and document and test interface preconditions, postconditions, errors, and transaction obligations.
- [ ] 3.3 Move application-defined exceptions under `exceptions`, update exception mappings, and verify unchanged error responses.
- [ ] 3.4 Update architecture checks and negative tests to enforce package ownership, interface-versus-implementation dependencies, provider isolation, domain independence, and service independence from generated DTOs.

## 4. Jakarta validation

- [ ] 4.1 Move custom validation rules and validators under `utils.validator`; express applicable shape and stateful rules using Jakarta constraints.
- [ ] 4.2 Preserve query validation, ordered error selection, authorization ordering, and existing HTTP error mappings through focused regression tests.
- [ ] 4.3 Preserve transactional checks, locked balance handling, and replay-before-quote-validation behavior; run concurrency and replay tests.

## 5. Documentation and verification

- [ ] 5.1 Add JavaDocs for handwritten production and test types and members, and add or configure a repeatable coverage check for handwritten and generated sources.
- [ ] 5.2 Apply `@RequiredArgsConstructor` where constructor injection and initialization remain equivalent, retaining explicit constructors where needed.
- [ ] 5.3 Remove empty application and test source directories without deleting nonempty or user-owned content.
- [ ] 5.4 Run clean Java 25 Maven tests, PostgreSQL integration and concurrency tests, architecture checks, generated-documentation checks, and existing startup verification; address failures.
- [ ] 5.5 Run `openspec validate refactor-java-architecture-validation --type change --strict` before archive.
