# event-settlement Specification

## Purpose

TBD: Describe how trusted outcomes settle event bets and credit winners.

## Requirements

### Requirement: Record a valid event outcome

The service SHALL accept an outcome from a trusted caller for a known event ID and one winning driver number. It SHALL accept the supplied driver as the winner only if the event has finished, is not cancelled, and the driver is a participant in that event. The service SHALL record the outcome even if there are no bets. A repeat submission of the same outcome SHALL return the original settlement result without any additional effects. A different winner for the same event SHALL be rejected.

#### Scenario: Record an outcome for an event with no bets
- **GIVEN** a known, finished event has driver 1 in its market and no bets
- **WHEN** the trusted caller submits driver 1 as the winner
- **THEN** the service records the result and reports that zero bets were settled

#### Scenario: Reject an outcome for an unfinished event
- **GIVEN** the submitted driver is on the roster of an unfinished event
- **WHEN** the caller submits that driver as the winner
- **THEN** the request is rejected and no outcome or balance change is recorded

#### Scenario: Reject a winner from a different event
- **GIVEN** driver 44 participated in a different event but is absent from the submitted event's driver market
- **WHEN** the caller declares driver 44 the winner of the submitted event
- **THEN** the request is rejected and no bets are settled

#### Scenario: Retry after settlement
- **GIVEN** a finished event has been settled with driver 1 as the winner
- **WHEN** a caller submits the same outcome again
- **THEN** the original result is returned without settling or paying twice

#### Scenario: Submit a conflicting winner
- **GIVEN** a finished event has been settled with driver 1 as the winner
- **WHEN** a caller submits a different participating driver as the winner
- **THEN** the submission is rejected without changing the original outcome or balances

### Requirement: Use Strapi REST envelopes for outcome submissions

`PUT /api/events/{documentId}/outcome` SHALL address the event by its public `documentId` and accept `data.winningDriverNumber`. A successful response SHALL return the flat settlement result under `data` with `meta: {}`. Rejections SHALL return `data: null` with an `error` object containing `status`, `name`, `message`, and `details`.

#### Scenario: Settle the event identified in the catalog
- **GIVEN** a trusted caller has a finished event's catalog `documentId`
- **WHEN** the caller submits that ID in the outcome URL and the winner in `data.winningDriverNumber`
- **THEN** the response identifies the same event in `data.eventDocumentId` and returns the settlement totals under `data`

### Requirement: Pay winners using accepted odds

The service SHALL mark pending bets on the event as won or lost. Each winning payout SHALL be the stake multiplied by the odds accepted at placement. Losing bets SHALL pay zero and incur no further debit. Bets on other events SHALL remain unchanged. A successful response SHALL identify the outcome and report won and lost counts and the total credited.

#### Scenario: Pay winners using their accepted odds
- **GIVEN** one user has a EUR 12.50 bet at odds of 3 on driver 1, another has a EUR 5.00 bet on driver 44, and both started at EUR 100.00
- **WHEN** driver 1 is recorded as the winner
- **THEN** the first bet is won and the second is lost, the result reports EUR 37.50 credited, and the users' balances are EUR 125.00 and EUR 95.00 respectively

### Requirement: Close and settle the event atomically

Recording an outcome SHALL atomically close the event to new wagers, update its bet statuses, and credit winners. A placement racing with settlement SHALL either be accepted and included in that settlement or be rejected without a debit.

#### Scenario: Reject a bet after the outcome is recorded
- **GIVEN** a user holds an unexpired quote for a settled event
- **WHEN** the user attempts a new wager for that event
- **THEN** the wager is rejected and the user's balance is unchanged

#### Scenario: Placement and settlement race
- **WHEN** a new valid bet and the outcome for the same event are submitted concurrently
- **THEN** either the accepted bet is included in settlement or the bet is rejected without being debited

#### Scenario: Failed settlement can be retried
- **GIVEN** settlement cannot complete while crediting winners
- **WHEN** the outcome submission fails
- **THEN** none of that outcome's status or balance changes take effect and the submission can be retried
