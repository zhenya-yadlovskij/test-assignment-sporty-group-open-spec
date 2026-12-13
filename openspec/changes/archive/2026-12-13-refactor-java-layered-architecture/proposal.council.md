# Council Notes: proposal

## Author Summary
Proposed a layer-first reorganization with behavior preservation and automated boundary checks.

## Reviewer Challenges
- Dependency rules and provider placement need explicit design and verification.
- Package moves can affect discovery, generated references, configuration, and transactions.
- Architecture checks should run in normal verification, and behavioral assertions must remain intact.

## Resolutions
- Accepted: Require explicit layer rules, provider isolation, and normal-build enforcement.
- Accepted: Identify package-sensitive wiring and transaction compatibility as verification risks.
- Deferred: Select the provider implementation location and precise dependency matrix in the design.
- User-directed addition after review: apply Lombok across eligible handwritten code without semantic changes; generated sources and redundant or unsafe replacements are excluded.

## Remaining Risks
- The existing provider-isolation ADR is proposed rather than accepted; the design must account for its actual status.
