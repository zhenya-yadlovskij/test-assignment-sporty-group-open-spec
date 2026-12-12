## Context

This is a greenfield backend. The [proposal](proposal.md) defines the gift-credit scope; the [catalog](specs/f1-event-catalog/spec.md), [placement](specs/bet-placement/spec.md), and [settlement](specs/event-settlement/spec.md) specs describe the three use cases. There are no existing application modules, data, API consumers, or in-force ADRs in the repository.

OpenF1’s [public documentation](https://openf1.org/docs) provides `/sessions` with a session key, session type/name, year, country, start/end timestamps and cancellation flag, and `/drivers` with full names and driver numbers scoped to a session key. Free historical coverage begins in 2023; the service uses its own recorded winner for settlement.

## Goals / Non-Goals

**Goals:** Deliver the three use cases through one API-first Spring Boot backend. Isolate provider-specific data access and keep each **Single Bet**, **User Balance**, and **Event Outcome** consistent under retries, concurrent requests, and partial failures.

**Non-Goals:** Registration, customer authentication, real-money movement, live data, combined wagers, automated outcome retrieval, cancellation refunds, and outcome corrections. The first release is a controlled gift-credit sandbox; users are pre-provisioned, and the outcome submitter has separate trusted access.

## Decisions

### Container view

Lightweight C4 container view in Mermaid, assuming one deployable application and one PostgreSQL database for the first release.

```mermaid
flowchart LR
    client["Client for registered users"]
    submitter["Trusted outcome submitter"]
    provider["OpenF1 (external event data provider)"]
    subgraph service["F1 Betting Service"]
        backend["Spring Boot API (Java 25)"]
        database[("PostgreSQL")]
    end
    client -->|List events and place bets| backend
    submitter -->|Report winning driver| backend
    backend -->|Read sessions and driver rosters over HTTPS| provider
    backend -->|Store event identities, wagers, outcomes and balances| database
```

- The API serves both client types; the outcome operation requires a separate deployment-configured service credential.
- Provider calls serve catalog discovery. Placement and settlement use persisted event and roster data and do not require a live provider call.
- PostgreSQL owns the state needed to place a bet or settle an event atomically.
- Environment-specific access and deployment details are captured under Open Questions.

### OpenAPI is the HTTP contract

Author OpenAPI before controllers. Generate Spring interfaces and transport models from it as part of the Maven build on Java 25. Implement adapters against the generated interfaces and verify the implementation against the contract. Keep HTTP DTOs out of the application and domain layers. Code-first annotations were considered; they would make implementation the source of the public contract.

Use the [Strapi 5 REST API reference](https://docs.strapi.io/cms/api/rest) as the HTTP design reference. Adopt its `/api` path prefix, opaque string `documentId` for public document identity, `data` request envelope, flat `data` and `meta` success responses, and [REST error shape](https://docs.strapi.io/cms/error-handling#rest-errors). Keep database IDs private. The supported surface is the three betting operations below. Outcome submission is a custom idempotent operation, and each **Driver Market** is included as an inline event field without `populate`. Generic CRUD, field selection, relation population, and other CMS query features are out of scope.

| Operation | Initial contract |
| --- | --- |
| `GET /api/events` | Accept `filters[sessionType][$eqi]`, `filters[year][$eq]`, `filters[country][$eqi]`, `pagination[page]`, and `pagination[pageSize]`. Return a `data` array of flat event objects with `documentId`, `bettingState` (`OPEN`, `CLOSED`, or `UNAVAILABLE`), and `driverMarket`. Include `page`, `pageSize`, `pageCount`, and `total` in `meta.pagination`. |
| `POST /api/bets` | Body fields under `data`: `userId`, `eventDocumentId`, `driverNumber`, `stakeEur`, and `quoteToken`. Require `Idempotency-Key`. Return a flat `data` object containing the bet's `documentId`, accepted odds, pending status at placement, and balance as of acceptance, plus `meta: {}`. |
| `PUT /api/events/{documentId}/outcome` | Body: `data.winningDriverNumber`. Trusted callers receive a flat `data` object with the `eventDocumentId`, recorded winning driver number, won/lost counts, and total payout, plus `meta: {}`. The first successful submission records and settles the outcome; an identical replay returns that result. |

Use the [Strapi filter syntax](https://docs.strapi.io/cms/api/rest/filters) with implicit AND and the [page-based pagination convention](https://docs.strapi.io/cms/api/rest/sort-pagination#pagination-by-page). Declare the bracketed query keys explicitly in OpenAPI. Page numbers start at 1; the service's default page size is 10 and maximum is 20. Return `400` for invalid query values or unsupported filters and pagination keys. Sort by end time descending with a stable identity tie-breaker. Count filtered events before paging; fetch driver rosters only for the selected page.

Use decimal strings for EUR amounts with no more than two fractional digits on input and exactly two on output. Return errors as `{"data":null,"error":{"status":400,"name":"ValidationError","message":"…","details":{}}}` with the matching HTTP status. Document missing IDs, invalid quotes/selections, state and idempotency conflicts, and retryable provider errors in the same envelope. Mark catalog responses containing odds as non-cacheable by clients. Use Spring Boot layers for HTTP adaptation, use-case orchestration, domain rules, and persistence/provider adapters. Use Lombok for constructors and similar handwritten boilerplate where practical; generated code is owned by the generator.

### Normalize providers behind an adapter

Define an application-owned port for session discovery and participant retrieval in service terms. Only the OpenF1 adapter knows `/sessions`, `/drivers`, upstream fields, or upstream access rules. Persist a unique `(provider namespace, provider session key)` mapped to a service-owned opaque event ID. The driver number is scoped to an event. Future adapters can supply sessions and participants without changing the HTTP or betting contracts; matching the same physical session across providers is outside this release.

Read OpenF1 sessions through bounded caching with request deadlines and a configurable request-rate budget. Apply filters before paging and fetch missing rosters only for that page. Respect historical access rules and map timeouts, rate limits, and malformed required upstream data to retryable dependency errors when no usable data is cached. A confirmed empty roster is temporarily unavailable and can be retried on a later listing. Persist the normalized event and first complete, nonempty roster before issuing quotes; reuse that published roster so accepted bets and settlement refer to the same participants. Provide stable IDs on discovery so the settlement caller can obtain them from the catalog, including for events with no bets. Passing upstream keys and DTOs to clients would couple future providers to OpenF1’s API; bulk ingestion would add scheduling and operational scope.

For the sandbox, treat a non-cancelled provider session whose reported end time has passed as finished, and accept the trusted caller’s choice only for a driver in its stored roster. The service does not fetch or infer the actual winner. The provider adapter controls which historical sessions are available to browse.

### Quote fresh odds and lock the accepted price

Draw independently and uniformly from 2, 3, and 4 for each driver in each response, including closed markets. For an open market, attach an **Odds Quote** as an opaque authenticated token containing the event ID, driver number, odds, and expiry (15 minutes). Sign and verify tokens using a configured key and standard library cryptography; use a clock that can be controlled in tests. Validate the token and event state before accepting a new bet, and persist the accepted odds so settlement never redraws odds. A quote can be used for separate valid wagers until expiry or settlement. Client-supplied odds could be changed by callers; storing every listing quote would add writes to each browse request.

### Use PostgreSQL transactions for gift credit and settlement

Use Flyway to create the user balances, event identities and participants, bets, and outcomes. Store EUR as integer cents with exact arithmetic. Seed pre-registered users out of band with a single EUR 100.00 initial balance and reject unknown IDs. Enforce database constraints for valid odds, positive stakes, non-negative balances, valid event/driver references, one outcome per event, and unique user-scoped idempotency keys.

- **Place:** Within a transaction, lock the event first and the user's balance second. Check for an accepted request with the same idempotency key before mutable eligibility or expiry checks; compare the canonical event, driver, stake, and quote and replay the stored confirmation or reject conflicting reuse. For a new bet, check open state, selection, quote and funds, then insert the pending bet and debit the balance together.
- **Settle:** Lock the same event row. Replay the stored summary for an identical outcome, or reject a conflicting winner. For a new outcome, validate completion and membership, lock affected users in a consistent order, persist the outcome, settle all pending wagers, and credit winners in the same transaction. The per-bet payout is stake × accepted odds or zero for a loss. Save the original outcome summary for replays.
- **Failure behavior:** Roll back all changes on failure. Event locks order placement versus settlement; balance locks protect concurrent writes across events. Keep network calls outside these transactions. This provides a single commit point without a queue or reconciliation job. Event-lock contention and the cost of large settlements are accepted for the initial scope.

## Risks / Trade-offs

- OpenF1 publishes historical data from 2023, free-tier rate limits, and non-commercial use terms → bound page and request sizes, reuse successful provider data, and verify deployment permissions for any use outside the sandbox.
- A provider may correct historical schedules or rosters after publication → use the stored roster consistently for a quoted selection and treat post-publish correction and resettlement as separate work.
- Random odds on each listing let users refresh for another offer → accept this sandbox behavior and always pay using the accepted quote rather than a later draw.
- An outcome and a bet can arrive together or be retried after a client timeout → use a common event lock, database uniqueness constraints, and persisted confirmations; exercise both races and rollback against PostgreSQL.

## Migration Plan

1. Establish the OpenAPI contract and Java 25 build, provision PostgreSQL, and apply the initial Flyway migrations to an empty database.
2. Pre-provision test and sandbox user IDs, configure the OpenF1 adapter, and supply deploy-time credentials for quote signing and outcome submission.
3. Verify catalog discovery, a bet debit, and settlement replay with an upstream fixture before enabling sandbox traffic. For an initial rollback, disable writes or revert to the last compatible application build; retain persisted balances, bets, and outcomes and repair migrations forward.

## Open Questions

- Which environment hosts the sandbox and provisions approved user IDs and the trusted outcome credential? This does not block implementing or testing the three operations locally.
