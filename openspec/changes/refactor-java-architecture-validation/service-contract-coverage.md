# Service interface contract coverage

The tests below invoke the services through interface-typed references, using
the production JDBC repositories against PostgreSQL. Provider, clock and random
draw are boundary substitutes. Names refer to methods in the indicated test
class. Tests demonstrate representative cases, not a proof over all possible
failures or concurrent schedules.

## BetPlacementService.place — BetPlacementServiceTest

| Documented obligation | Executable evidence |
| --- | --- |
| Non-null request, user and event; valid EUR amount; invalid shape or amount throws `IllegalArgumentException` | `rejectsMissingRequest`, `rejectsInvalidRequestShape` |
| Nonblank key of at most 200 characters; invalid key throws `IllegalArgumentException` | `rejectsInvalidIdempotencyKey`, `acceptsIdempotencyKeyOfMaximumLength` |
| New placement returns a confirmation, persists bet and debits balance atomically | `placesBetAtQuotedOddsAndDebitsBalanceAtomically` |
| Identical retry returns original confirmation | `retriesAnAcceptedRequestWithTheOriginalConfirmation` |
| Conflicting key or unplaceable bet throws `BetPlacementConflictException` | `rejectsReuseOfAnIdempotencyKeyWithDifferentPayload`, `rejectsBetForSettledEvent` |
| Missing required resource throws `BetResourceNotFoundException` | `rejectsUnknownEvent` |
| Insufficient balance throws `InsufficientFundsException` | `rejectsStakeExceedingBalance` |
| Locking, validation, debit and insert share a transaction; writes roll back on failure | `insertionFailureRollsBackTheDebit`, `concurrentWagersCannotOverdrawOneBalance`, and `OutcomeServiceTest.placementRacingSettlementIsEitherIncludedOrRejected` provide rollback and concurrency evidence |

## OutcomeService.record — OutcomeServiceTest

| Documented obligation | Executable evidence |
| --- | --- |
| Non-null event ID and positive driver; invalid input throws `IllegalArgumentException` | `rejectsNullEventId`, `rejectsNonpositiveWinner` |
| Record winner and return settlement | `recordsOutcomeForFinishedEventWithoutBets`, `paysWinningBetAtAcceptedOddsAndMarksLosingBetWithoutAdditionalDebit` |
| Identical retry returns existing result | `identicalOutcomeRetryReturnsOriginalSummary`, `concurrentReplayCreditsWinningBetsOnlyOnce` |
| Conflicting winner or un-settleable event throws `OutcomeConflictException` | `conflictingOutcomeDoesNotReplaceTheRecordedWinner`, `rejectsOutcomeForAnUnfinishedEvent`, `rejectsCancelledEvent` |
| Missing event or participant throws `BetResourceNotFoundException` | `rejectsUnknownEvent`, `rejectsWinnerOutsideTheEventRoster` |
| Recording and settlement atomic; failure rolls back writes | `creditFailureRollsBackSettlementAndAllowsRetry`, `concurrentReplayCreditsWinningBetsOnlyOnce` |

## CatalogDiscovery.list — CatalogDiscoveryTest

| Documented obligation | Executable evidence |
| --- | --- |
| Valid query returns matching page | `combinedFiltersMatchCompleteValuesWithoutCaseSensitivity`, `rosterIsFetchedOnlyForEventsOnTheSelectedPage` |
| Includes available rosters, odds, and signed open-market quotes | `openMarketHasUniformAllowedOddsAndAnExpiringBoundQuote`, `openMarketQuoteHasAValidSignature`, `confirmedEmptyRosterMarksTheMarketUnavailable`, `settledMarketStillDrawsOddsButHasNoQuote` |
| Discovery and roster persistence may occur; no promise of one provider/database transaction | `providerKeysRemainDistinctAndServiceIdsRemainStableAcrossListings`, `propagatesProviderFailureAfterDiscovery` |
| Provider and persistence failures propagate | `propagatesProviderFailureAfterDiscovery`, `propagatesPersistenceFailure` |
| Invalid odds draw throws `IllegalStateException` | `rejectsAnInvalidOddsDraw` |

## Limits

The suite cannot prove rollback for every conceivable failure or every
concurrent interleaving. The transaction requirement that validation itself is
within the transaction is supported by the placement/settlement race, but is
not independently observed for every validation path.
