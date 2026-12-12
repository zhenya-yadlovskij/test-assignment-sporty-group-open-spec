## Context

The [proposal](proposal.md) and [startup spec](specs/local-development-startup/spec.md) define a local launch path for the existing API. The root `pom.xml` targets Java 25 and generates the Spring HTTP interfaces from `openapi/openapi.yaml`. The manual startup path in `README.md` requires an externally configured datasource and separate credentials for signing an **Odds Quote** and submitting an **Event Outcome**. Spring Boot runs the existing Flyway migrations on startup; they include the demo-user seed. The PostgreSQL integration tests use `postgres:17-alpine`. The OpenF1 adapter fetches data when the catalog is requested, rather than at application startup.

All three repository ADRs are still marked proposed and have no supersession links. This design follows their direction for the OpenAPI contract, OpenF1 adapter, and PostgreSQL persistence.

## Goals / Non-Goals

**Goals:** Use `docker compose up --build` to start the API and PostgreSQL from a clean checkout, including local credentials and migrations. Make readiness visible and preserve local data and credentials across routine restarts.

**Non-Goals:** A frontend, offline catalog data, hot reload, production packaging policy, or changes to the betting API, schema, or manual Maven workflow.

## Decisions

### Local container view

Lightweight C4 container view in Mermaid, following the original service design. This assumes a local Docker installation and live access to OpenF1 for catalog requests.

```mermaid
flowchart LR
    dev["Developer"]
    openf1["OpenF1 (external service)"]
    subgraph local["Docker Compose on the developer's PC"]
        init["One-shot credential initializer"]
        api["Spring Boot API (Java 25)"]
        db[("PostgreSQL 17")]
        init -->|Writes local credential files for| api
        init -->|Writes database password for| db
        api -->|Runs Flyway and reads or writes state over JDBC| db
    end
    dev -->|HTTP via host loopback| api
    api -->|Requests sessions and drivers over HTTPS| openf1
```

- The API is the only service with a host port binding.
- PostgreSQL owns durable betting data in a named volume.
- The initializer runs to completion before its consumers start. Credential files live in named volumes.
- OpenF1 remains outside the local stack and is checked through real catalog requests separately from readiness.

### Build the executable JAR inside Docker

Add a root `Dockerfile` and `.dockerignore`. Use a multi-stage build with Java 25 and Maven 3.9+ for the existing Maven package goal, then run the Spring Boot executable JAR as an unprivileged user in a Java 25 runtime image. Include only the inputs the existing build needs, including `openapi/`, and leave host build outputs and secret files out of the build context. Skip test execution during the image build: the Testcontainers suite needs Docker access and runs separately. Use the same PostgreSQL 17 image family as the integration tests. A host Maven wrapper was considered, but it would still require host Java and a separately managed database.

### Generate project-local credentials before PostgreSQL or the API starts

Have a one-shot Compose service generate independent random values for the database password, quote-signing secret, and outcome credential. Write each complete value atomically, reuse valid files on subsequent runs, and fail clearly on unreadable or malformed existing files. Persist the database password and the two application credentials in separate named volumes so PostgreSQL only sees its own password. Consumers mount these volumes read-only and can read the files under their runtime identities. Use PostgreSQL's `POSTGRES_PASSWORD_FILE` support and Spring Boot configuration trees to supply the existing property keys, without changing application validation. Document an explicit Compose command for a trusted developer to read the outcome credential; do not print it automatically. Committed demo passwords or a manual `.env` bootstrap would undermine the zero-setup path and are unnecessary.

### Use ordered startup and a local readiness probe

In root `compose.yaml`, start PostgreSQL after the initializer succeeds, and start the API only after a bounded PostgreSQL health check succeeds over TCP. Spring Boot's existing Flyway startup applies pending migrations and seeds a fresh database before serving HTTP. Give the API a bounded in-container HTTP probe that expects the existing `400` validation response from a catalog request with an unsupported query parameter. That response comes from `CatalogQueryValidationFilter` before any provider call. The API's Compose health status therefore checks that it is serving HTTP after startup, while the separate database health status reports database availability. Probing a valid catalog request would conflate readiness with OpenF1 uptime and consume its request budget; a new health endpoint is unnecessary for this local workflow.

Publish the API on `127.0.0.1:18080` by default, forwarding to Spring Boot on port `8080` inside the container. Document an optional host port override for developers who already use `18080`.

## Risks / Trade-offs

- First build needs external images and Maven dependencies → document the network prerequisite and verify the build independently of OpenF1.
- OpenF1 may rate-limit or fail a catalog request after local readiness → document how to check both and preserve existing dependency errors.
- Removing just the database-password volume can leave a retained database with an inaccessible password → document that regular shutdown keeps all volumes and that a disposable reset removes the stack's data and credential volumes together.
- An image build does not exercise Testcontainers → run the existing Maven suite separately and verify the actual Compose stack from a clean checkout.

## Migration Plan

1. Add the build, Compose services, and README quick start. No application schema or API migration is required beyond normal Flyway runs.
2. Verify fresh startup and restart with the same volumes. Use a controlled OpenF1-compatible response for deterministic startup and betting checks, and document a separate live catalog check.
3. Keep the existing manual Maven path available. To stop using the Compose path, stop the stack without deleting volumes so local data remains available.

## Open Questions

None.
