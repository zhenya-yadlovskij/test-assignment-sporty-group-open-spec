## Why

This project needs its first backend for Formula 1 betting with gift credit. Registered users will be able to browse historical sessions, place wagers, and have their balances updated when an outcome is recorded.

## What Changes

- List historical **F1 Events** from OpenF1, with optional session type, year, and country filters. Each **Driver Market** shows drivers’ full names and numbers, with fresh random integer odds of 2, 3, or 4 on each listing. An **Odds Quote** lets a user bet at the displayed odds.
- Start each registered user with a **User Balance** of EUR 100 in gift credit. Identify the user by the supplied user ID; registration, deposits, and withdrawals are outside the service’s scope.
- Accept a **Single Bet** on one driver per wager, with a matching quote and a positive EUR stake no greater than the available balance. Persist the accepted odds and debit the stake together. Eligible historical events accept bets until the service records their **Event Outcome**.
- Accept the event ID and winning driver number for settlement. Verify that the event has finished and the driver belongs to it before recording the supplied winner. Mark all bets on the event as won or lost and credit each winner with stake × accepted odds. Repeating the same outcome does not pay again; a conflicting outcome is rejected.

## Capabilities

### New Capabilities

- `f1-event-catalog`: List and filter historical events with their driver markets and odds quotes through a provider-independent API.
- `bet-placement`: Place and persist a single-selection wager at quoted odds and debit its stake from the user’s gift-credit balance.
- `event-settlement`: Record a valid outcome for a finished event, settle all bets on it, and credit winners once.

### Modified Capabilities

## Impact

- Introduces a layered Java 25 and Spring Boot backend, an API-first OpenAPI contract, Lombok where practical, and a relational database managed with Flyway.
- OpenF1 is the first event data provider. Keep its API details behind an adapter so future providers do not change the service’s betting and settlement contracts.
- OpenF1 historical coverage begins in 2023. Its published rate limits and data-use terms apply to deployments using that provider.
