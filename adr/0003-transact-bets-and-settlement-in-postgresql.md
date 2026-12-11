# ADR 0003: Transact bets and settlement in PostgreSQL

- Status: proposed
- Date: 2026-12-11

## Context

Bet placement debits gift credit and settlement closes an event and credits winners. Requests may race or be retried, and a partial debit or payout would leave the service inconsistent.

## Decision

Use PostgreSQL, with Flyway-managed migrations, as the authoritative store for events, bets, outcomes, and balances. Commit each placement or settlement in one transaction. Serialize both operations on the event row and serialize balance updates on user rows. Preserve uniqueness and replay results in the database.

Using asynchronous balance adjustments would require handling partial visibility, retries across multiple writes, and reconciliation. The first release's scale does not require that split.

## Consequences

- Accepted bets and debits commit together; outcomes and payouts commit together.
- The database enforces core invariants across application instances. Larger settlements can hold locks longer, so contention needs measurement if usage grows.
