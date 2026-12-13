# Local Development Startup Specification

## Purpose
TBD

## Requirements

### Requirement: Start the local backend and database with one command
From the repository root, `docker compose up --build` SHALL build and start the F1 betting API and its PostgreSQL database without host Java, Maven, or PostgreSQL, a developer-created `.env` file, or manual credential setup. The API SHALL be reachable at `http://127.0.0.1:18080` by default, and PostgreSQL SHALL have no published host port.

#### Scenario: Start from a clean checkout
- **GIVEN** Docker with Compose is running, the default port is available, and image and build dependency downloads are available
- **WHEN** a developer runs `docker compose up --build` from a clean checkout
- **THEN** the API and PostgreSQL start without any other setup command
- **AND** the API is accessible at `http://127.0.0.1:18080` through host loopback only, with no PostgreSQL port published

### Requirement: Initialize and retain local data
The service SHALL apply pending Flyway migrations on startup. A new local database SHALL include the existing demo users with EUR 100.00 each. Routine shutdown and subsequent startup SHALL preserve stored bets, outcomes, and balances.

#### Scenario: Initialize a new local database
- **WHEN** a developer starts the stack with no existing local database
- **THEN** the existing migrations provision the two documented demo users with EUR 100.00 each before the API is ready

#### Scenario: Resume work after a shutdown
- **GIVEN** a developer changed a demo user's balance by placing a bet
- **WHEN** the developer runs `docker compose down` and starts the stack again
- **THEN** the recorded bet and changed balance are still available

### Requirement: Provision usable local credentials
The local stack SHALL generate separate quote-signing and outcome-submission credentials that satisfy the application's existing validation, retain them across routine shutdowns, and keep credential values out of source control and startup logs. The README SHALL document how a developer with access to the local Compose stack can retrieve the outcome credential explicitly.

#### Scenario: Run a trusted outcome request locally
- **GIVEN** the local stack is ready and a historical event is eligible for settlement
- **WHEN** a developer retrieves the local outcome credential and submits a valid outcome using it
- **THEN** the API accepts the credential under its existing outcome authentication rules

### Requirement: Report readiness separately from the event provider
The local stack SHALL expose a documented readiness signal that succeeds only once the API is serving requests and startup migrations have completed. Readiness SHALL NOT require OpenF1 to be reachable. By default, catalog requests SHALL continue to use live OpenF1.

#### Scenario: Start while OpenF1 is unreachable
- **GIVEN** downloads needed to build the stack are available but OpenF1 is unreachable
- **WHEN** the developer starts the stack
- **THEN** the API reports local readiness after migrations complete
- **AND** a catalog request that needs uncached OpenF1 data returns the existing dependency error
