## Why

Starting the F1 betting service locally requires installing Java, Maven, and PostgreSQL, configuring the datasource, and generating two secrets. A developer should be able to start the backend and its database from a clean checkout with one command.

## What Changes

- Make `docker compose up --build` at the repository root build and start the existing Spring Boot API and PostgreSQL. Developers need a running Docker installation with Compose, with no host Java, Maven, PostgreSQL, or manual environment setup.
- Generate independent local credentials for signing an **Odds Quote** and submitting an **Event Outcome** under the existing validation rules. Document how a trusted local caller retrieves the outcome credential.
- Apply pending Flyway migrations at startup for both fresh and retained databases. Provision the existing demo users on a fresh database and preserve existing bets, outcomes, and balances across routine shutdowns and restarts.
- Make the API available at `http://127.0.0.1:18080` by default without publishing a PostgreSQL port. Document how to verify readiness after database initialization and migrations, independently of live OpenF1 availability.
- Keep live OpenF1 as the default event data source. Preserve existing HTTP contracts and the manual Maven workflow.

## Capabilities

### New Capabilities

- `local-development-startup`: Build, start, verify, and stop the betting service and its database locally with Docker Compose.

### Modified Capabilities

## Impact

- Adds a Docker build, Compose configuration, and a local quick start to the README.
- Reuses the existing PostgreSQL migrations, demo users, and outcome authentication.
- The first build requires network access to fetch container images and Maven dependencies. Catalog requests still depend on live OpenF1 availability.
