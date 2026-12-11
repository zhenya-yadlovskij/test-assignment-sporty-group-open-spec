# ADR 0002: Isolate F1 event providers

- Status: proposed
- Date: 2026-12-11

## Context

OpenF1 supplies the initial historical session and driver data. The service expects more providers. Provider IDs can overlap, while accepted bets and outcomes need stable event identities.

## Decision

Define an application-owned port that accepts and returns normalized event and participant data. Implement OpenF1 as an adapter. Persist provider namespace plus session key as the source identity and expose a service-owned opaque event ID. Store the published roster for placement and settlement.

Exposing the OpenF1 schema or event keys directly would make those contracts dependencies of clients and betting data. Resolving provider IDs or rosters only at settlement time would make outcomes depend on upstream availability.

## Consequences

- New adapters do not require changes to the betting and settlement contracts.
- The service maintains mappings and roster snapshots. Dedupe between providers that describe the same physical session is a separate decision.
