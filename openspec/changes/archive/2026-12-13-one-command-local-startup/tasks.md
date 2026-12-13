## 1. Package the local stack

- [x] 1.1 Add the multi-stage `Dockerfile` and `.dockerignore` from [the design](design.md). Verify that the Java 25 build generates the OpenAPI sources and packages an executable Spring Boot JAR without using host build outputs.
- [x] 1.2 Add the Compose credential initializer, PostgreSQL 17 service, and named volumes. Verify that initialization generates valid credentials, reuses them on repeated runs, and leaves PostgreSQL off host ports.
- [x] 1.3 Wire the API service to the generated configuration and database, add the ordered startup checks, and publish `127.0.0.1:18080` to container port `8080` with an optional host port override. Confirm `docker compose config` succeeds with no `.env` file.

## 2. Document and verify startup

- [x] 2.1 Update the README with the Docker prerequisite, `docker compose up --build`, the API address, readiness and live catalog checks, demo user IDs, outcome credential retrieval, shutdown, an explicit disposable reset, and port-conflict handling. Keep the existing manual Maven path.
- [x] 2.2 Verify the [startup spec](specs/local-development-startup/spec.md) from a clean checkout with no pre-existing Compose volumes or local configuration. Confirm that the API becomes healthy, Flyway created the demo users with their original balances, and no PostgreSQL port or generated credentials appear in normal startup output.
- [x] 2.3 With a controlled test provider override, verify a catalog request, bet placement, and authorized outcome submission. Bring the stack down and up without deleting volumes and check that recorded bets, outcomes, balances, and credentials persist. Verify that an unavailable provider leaves startup healthy and returns the existing catalog dependency error when data is requested.
- [x] 2.4 Run the existing Maven test suite, including PostgreSQL Testcontainers, separately from the image build. Verify the default Compose configuration still uses live OpenF1 and preserves the contract, provider boundary, and persistence approach reviewed in [the ADR manifest](adr.md).
- [x] 2.5 Run `openspec validate one-command-local-startup --type change --strict` before archive.
