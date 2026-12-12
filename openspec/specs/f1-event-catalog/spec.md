# f1-event-catalog Specification

## Purpose

TBD: Describe discovery and browsing of historical F1 events and driver markets.

## Requirements

### Requirement: List and filter historical F1 events

The service SHALL list historical, non-cancelled F1 sessions available from its event provider, using OpenF1 initially. Each event SHALL include a stable service event ID, session name and type, year, country, start and end times, and whether betting is open, closed, or unavailable. Session type, year, and country SHALL be optional filters that combine with AND semantics. Session type and country SHALL match full values case-insensitively. Listing SHALL support bounded pages in consistent order.

#### Scenario: Combine three filters
- **GIVEN** the provider has a 2023 Sprint Qualifying session and a Race session in Belgium, and a 2023 Sprint Qualifying session in another country
- **WHEN** a caller lists events for type `sprint qualifying`, year `2023`, and country `belgium`
- **THEN** only the 2023 Belgian Sprint Qualifying session is returned, with its event details and betting state

#### Scenario: Browse without filters
- **GIVEN** the provider has historical events from multiple seasons, a cancelled session, and an upcoming session
- **WHEN** a caller requests consecutive pages without filters from the unchanged catalog
- **THEN** the pages contain the available historical, non-cancelled events without duplicates, and each event keeps the same ID on later listings

#### Scenario: No events match
- **WHEN** valid filters match no historical events
- **THEN** the service returns a successful empty page

### Requirement: Use Strapi REST conventions for event discovery

`GET /api/events` SHALL accept `filters[sessionType][$eqi]`, `filters[year][$eq]`, and `filters[country][$eqi]`, and one-based `pagination[page]` and `pagination[pageSize]`. The response SHALL expose each flat event object with its public `documentId` and inline `driverMarket` in `data`, with `page`, `pageSize`, `pageCount`, and `total` in `meta.pagination`.

#### Scenario: Retrieve a filtered page
- **GIVEN** five historical Belgian events match the year filter
- **WHEN** a caller uses the bracketed country and year filters and requests page 2 with page size 2
- **THEN** `data` contains the next two event objects with their `documentId` values and driver markets
- **AND** `meta.pagination` reports page 2, page size 2, page count 3, and total 5

#### Scenario: Reject an unsupported filter operator
- **WHEN** a caller requests `filters[country][$contains]=Belg`
- **THEN** the service returns HTTP 400 with `data: null` and an `error` object containing `status`, `name`, `message`, and `details`

### Requirement: Return a driver market with fresh random odds

For each participant in a listed event, the service SHALL return the driver's full name and number and independently draw uniform integer odds from 2, 3, and 4. Every listing SHALL use fresh draws, which can repeat the same value.

#### Scenario: List an open driver's market
- **GIVEN** an open historical session has drivers Max Verstappen (1) and Lewis Hamilton (44)
- **WHEN** a caller lists that event twice
- **THEN** both responses name both drivers and give their numbers, with an allowed odds value drawn for each driver per listing

### Requirement: Offer quotes for open markets

For each driver in an open market, the listing SHALL include a server-issued quote and its expiry, bound to that event, driver number, and displayed odds. A settled event SHALL be shown as closed and SHALL NOT issue quotes.

#### Scenario: Quote the displayed selection
- **WHEN** a caller lists an open event and sees driver 1 offered at odds of 3
- **THEN** the listing gives a quote for driver 1 in that event at odds of 3 and states when the quote expires

#### Scenario: List a settled event
- **GIVEN** a historical event has a recorded outcome
- **WHEN** a caller lists that event
- **THEN** the event is closed and its driver market includes odds but no quote that can be used to place a bet

### Requirement: Distinguish missing data from provider failure

If the provider confirms a session has no available participants, the service SHALL return an empty driver market and indicate that betting is unavailable for that event. If data required to construct the page cannot be obtained from the provider or an available cache, the service SHALL return a dependency error without presenting missing data as a successful empty result.

#### Scenario: No participant data has been published
- **GIVEN** the provider successfully returns no drivers for the session
- **WHEN** the session appears on a listing
- **THEN** it has an empty driver market and is unavailable for betting

#### Scenario: Driver data is temporarily unavailable
- **GIVEN** a driver's roster lookup required for the page times out and no usable cached roster exists
- **WHEN** a caller requests the page
- **THEN** the service returns a retryable dependency error
