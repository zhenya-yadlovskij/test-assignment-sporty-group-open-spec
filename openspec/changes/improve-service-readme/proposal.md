## Why

Template documentation obscures the F1 betting service's instructions. A reader needs a focused guide to start the service and exercise its supported workflow.

## What Changes

- Remove template-related sections from `README.md`, retaining service-specific guidance.
- Preserve and clarify Docker Compose and manual Maven startup, prerequisites, readiness, demo users, and safe credential handling.
- Provide concrete steps for browsing **F1 Events** and their **Driver Markets**, using an **Odds Quote** to place a **Single Bet**, and submitting an **Event Outcome**.
- Reference `openapi/openapi.yaml` for the complete API contract; keep instructions consistent with the existing startup specification.

## Capabilities

### New Capabilities

- `service-readme`: Service-specific documentation for starting the application and using its supported betting workflow.

### Modified Capabilities

None.

## Impact

- Implementation scope is limited to `README.md`; no application, API, or tooling changes.
- OpenSpec planning artifacts describe the documentation change.
