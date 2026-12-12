# bet-placement Specification

## Purpose

TBD: Describe the behavior for placing a single bet at quoted odds.

## Requirements

### Requirement: Place a single bet at quoted odds

An eligible bet on a historical event SHALL persist as pending at the accepted odds and atomically debit the stake. The confirmation SHALL include the bet ID, accepted odds, and resulting balance. Users SHALL be able to place multiple separate wagers until the event's outcome is recorded.

#### Scenario: Place a bet on a historical session
- **GIVEN** a registered user has EUR 100.00 and a valid quote at odds of 3 for driver 1 in an unsettled historical event
- **WHEN** the user wagers EUR 12.50 on that selection
- **THEN** a pending bet is confirmed at odds of 3 and the balance becomes EUR 87.50

### Requirement: Use Strapi REST envelopes for bet submissions

`POST /api/bets` SHALL take `userId`, `eventDocumentId`, `driverNumber`, `stakeEur`, and `quoteToken` in a `data` object. An accepted response SHALL return the flat confirmation in `data`, expose the bet ID as `documentId`, and include `meta: {}`. Rejections SHALL return `data: null` with an `error` object containing `status`, `name`, `message`, and `details`.

#### Scenario: Refer to the event by its catalog identity
- **GIVEN** a user found an open event with a `documentId` in the catalog
- **WHEN** the user places a valid bet with that value in `data.eventDocumentId`
- **THEN** the confirmation returns the bet's own `data.documentId` and the accepted odds under `data`

### Requirement: Validate the wager and honor its quoted price

A wager SHALL identify one registered user by user ID and one driver by event ID and driver number. It SHALL specify a positive EUR stake to at most cent precision, no greater than the available balance, with a valid unexpired odds quote issued by the service for that selection.

#### Scenario: A new quote does not invalidate an earlier offer
- **GIVEN** a user holds an unexpired quote at odds of 2 and a later listing shows odds of 4 for the same open selection
- **WHEN** the user submits a valid bet with the earlier quote
- **THEN** the bet is accepted at odds of 2

#### Scenario: Reject a quote for a different driver
- **GIVEN** a quote is valid for driver 1 in the requested event
- **WHEN** the user attempts to bet on driver 44 using that quote
- **THEN** no bet is created and the user's balance is unchanged

#### Scenario: Reject an expired quote
- **WHEN** a registered user submits a new bet with a quote past its expiry
- **THEN** no bet is created and the user's balance is unchanged

### Requirement: Protect gift credit on invalid or concurrent requests

Each pre-provisioned user SHALL receive exactly EUR 100.00 in gift credit once. The service SHALL NOT expose deposits or withdrawals, or create a user from an unknown ID. Rejected bets, including those for ineligible selections or events with a recorded outcome, SHALL NOT create bets or debit stakes. Concurrent wagers SHALL NOT overdraw a balance.

#### Scenario: Reject an unknown user ID
- **WHEN** a caller submits a bet with an unregistered user ID
- **THEN** the request is rejected without creating a user or granting credit

#### Scenario: Concurrent bets compete for funds
- **GIVEN** a user has EUR 100.00 and two eligible selections
- **WHEN** two distinct EUR 70.00 wagers are submitted concurrently
- **THEN** exactly one is accepted, the other is rejected for insufficient funds, and EUR 30.00 remains

### Requirement: Make accepted bet submissions safe to retry

A bet request SHALL include an idempotency key scoped to the user. Repeating an accepted request with the same key and payload SHALL return the original confirmation, even if the quote has since expired or the event has closed. Reusing the key for a different payload SHALL be rejected without a new debit.

#### Scenario: Retry a bet after its first confirmation is lost
- **GIVEN** the original EUR 12.50 wager was accepted and its quote has since expired
- **WHEN** the caller retries with the same user ID, request, and idempotency key
- **THEN** the service returns the same bet ID and original confirmation without debiting another EUR 12.50

#### Scenario: Reuse the key for a different stake
- **GIVEN** a bet was accepted with the user's idempotency key
- **WHEN** the user submits another stake with that key
- **THEN** the service rejects the request and stores no additional bet
