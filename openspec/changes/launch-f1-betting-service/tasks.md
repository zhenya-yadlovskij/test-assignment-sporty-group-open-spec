## 1. HTTP contract and service foundation

- [ ] 1.1 Author and validate the OpenAPI contract for catalog, betting, and outcome submission before writing controllers. Specify the [Strapi 5 REST](https://docs.strapi.io/cms/api/rest) conventions selected in the [design](design.md) and [ADR 0001](../../../adr/0001-use-openapi-as-the-http-contract.md): `/api` routes, `documentId`, `data`/`meta` envelopes, explicit bracketed filters and pagination, and standard error fields. Document quote and EUR formats, idempotency, and the trusted outcome credential.
- [ ] 1.2 Bootstrap the Java 25 Maven and Spring Boot build with OpenAPI interface/model generation and Lombok for handwritten boilerplate. Set up the HTTP, application, domain, and adapter layers and verify a clean build generates the API types.
- [ ] 1.3 Add PostgreSQL and Flyway migrations for user balances, event identities/participants, bets, and outcomes, with the uniqueness, foreign-key, amount, and odds constraints from [ADR 0003](../../../adr/0003-transact-bets-and-settlement-in-postgresql.md) and the design. Verify migrations on an empty PostgreSQL database and seed pre-registered demo/test users with EUR 100.00 each without resetting existing balances.

## 2. Historical event catalog and odds

- [ ] 2.1 Implement the normalized provider port and OpenF1 adapter using `/sessions` and `/drivers`, preserving session type, year, country, time bounds, cancellation, and participant numbers and names. Verify mapping, request budgets/timeouts, and empty versus failed upstream responses against fixtures. Follow [ADR 0002](../../../adr/0002-isolate-f1-event-providers.md).
- [ ] 2.2 Implement catalog discovery with stable event IDs and stored rosters, optional combined filters, bounded paging, and market state. Verify overlapping provider source IDs map to distinct service IDs and catalog pages keep stable identities without live upstream test calls.
- [ ] 2.3 Implement fresh odds draws and expiring server-issued quotes for open markets. Wire the generated catalog interface and exercise the [catalog spec](specs/f1-event-catalog/spec.md), including missing rosters, settled markets, and repeat listings with a controlled random source.

## 3. Wager placement

- [ ] 3.1 Implement exact EUR conversion, registered-user and selection validation, and quote verification with an injectable clock. Verify invalid, expired, and mismatched quotes and zero, negative, or sub-cent stakes are rejected.
- [ ] 3.2 Implement the transactional bet and debit with locked odds and a persistent user-scoped idempotency key and confirmation. Wire the generated bet interface and exercise the [placement spec](specs/bet-placement/spec.md), including exact-balance stakes, duplicate requests, and two concurrent wagers competing for one balance.

## 4. Outcome and settlement

- [ ] 4.1 Implement the trusted outcome operation with completed-session and participant checks and one authoritative outcome per event. Verify access control, zero-bet settlement, identical retry, and conflicting winner rejection.
- [ ] 4.2 Implement win/loss status updates and credits in the outcome transaction. Verify winning settlement uses accepted odds and losing bets receive no credit or further debit. Verify multiple wins for one user and unrelated events.
- [ ] 4.3 Exercise the [settlement spec](specs/event-settlement/spec.md) against PostgreSQL: race placement with settlement, race repeated outcome submissions, and inject a credit failure to verify rollback followed by a successful retry.

## 5. End-to-end verification

- [ ] 5.1 Run contract and end-to-end checks using PostgreSQL and fixture provider data. Verify URL-encoded bracketed queries, `meta.pagination`, success and error envelopes, and using the catalog `documentId` for placement and settlement. Verify the resulting balance and status changes and retry both writes without duplicate money movement.
- [ ] 5.2 Verify local startup/configuration instructions cover Java 25, Flyway, demo user IDs, OpenF1 configuration, and the signing and outcome credentials. Run `openspec validate launch-f1-betting-service --type change --strict` before archive.
