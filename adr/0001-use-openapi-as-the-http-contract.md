# ADR 0001: Use OpenAPI as the HTTP contract

- Status: proposed
- Date: 2026-12-11

## Context

The new Java 25 Spring Boot service needs a client contract for event discovery, bet placement, and outcome submission. The project requires an API-first approach.

## Decision

Keep the hand-authored OpenAPI document as the source for public HTTP contracts. Generate Spring interfaces and transport models in the build. Implement adapters against them and map to application types at the HTTP boundary. Use automated checks for contract drift.

Use the [Strapi 5 REST API reference](https://docs.strapi.io/cms/api/rest) for the applicable HTTP conventions: `/api` routes, public string `documentId` values, request and response envelopes, filters, and pagination. OpenAPI defines the exact subset and the domain-specific bet and outcome operations.

Generating OpenAPI from annotated controllers would defer review of client-facing details. Implementing generic Strapi CRUD and CMS features would expose operations outside the betting use cases.

## Consequences

- Clients can review request shapes, responses, and errors before implementation.
- Contract changes require updating the OpenAPI source and regenerating interfaces; the generator version is a build dependency.
- Domain and provider models can evolve independently of generated DTOs.
