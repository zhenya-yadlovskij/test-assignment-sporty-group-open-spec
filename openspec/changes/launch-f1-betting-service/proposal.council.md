# Council Notes: proposal

## Author Summary

The draft separated event discovery, single-bet placement, and settlement. It proposed server-issued odds quotes and fixed accepted odds for payout.

## Reviewer Challenges

- Require the service to verify that an event has finished before settlement; keep that separate from the betting cutoff.
- State the project-specific motivation and clarify one selection per wager, quote matching, and stake validation.
- Carry the race between placement and settlement into the specs and keep provider limits visible.

## Resolutions

- Accepted: State that the service checks event completion and driver membership; an eligible event remains bettable until its outcome is recorded.
- Accepted: Scope the motivation to this project and clarify matching quotes, positive stakes, and one selection per wager.
- Deferred: Capture concurrent placement and settlement in the specs; document the quote lifetime and pre-provisioned user accounts in the design.

## Remaining Risks

- OpenF1 coverage, rate limits, and terms constrain use of the initial adapter.
