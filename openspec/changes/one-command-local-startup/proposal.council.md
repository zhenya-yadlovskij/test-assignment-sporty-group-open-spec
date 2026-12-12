# Council Notes: proposal

## Author Summary

The draft proposed a one-command Docker Compose stack with auto-provisioned local credentials, persistent PostgreSQL data, and live OpenF1.

## Reviewer Challenges

- Define startup success after database initialization and migrations, independently of OpenF1.
- Clarify that pending migrations also apply to retained data without resetting existing balances.
- Explain the difference between routine shutdown and explicit volume deletion, and account for port conflicts.

## Resolutions

- Accepted: Defined successful startup, migration behavior, and continued use of the existing credential validation.
- Accepted: Addressed volume deletion and port conflicts in the design and documentation scope.

## Remaining Risks

- A healthy local stack may still be unable to serve catalog requests if OpenF1 is unavailable.
