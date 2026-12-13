# Council Notes: proposal

## Author Summary

The draft proposes a behavior-preserving Java package refactor, Jakarta Validation adoption, framework upgrade, generated-code relocation, and comprehensive documentation.

## Reviewer Challenges

- The existing service-owned repository contract convention conflicts with placing interfaces under `repository`.
- Validation ordering, error responses, concurrency, and generated-member documentation need verifiable guarantees.
- Latest-version claims and constructor substitution need compatibility checks.
- Liskov substitution and dependency checks need concrete contract expectations.

## Resolutions

- Accepted: Explicitly change the repository contract convention while prohibiting dependencies on concrete implementations.
- Accepted: Specify error, ordering, transaction, documentation, interface-contract, and dependency preservation requirements.
- Accepted: Select and verify compatible stable versions during implementation and preserve constructor semantics.
- Deferred: Detailed sequencing and technical verification belong in the design, specifications, and tasks.

## Remaining Risks

- Generator customization and the Spring Boot major upgrade may require more work than a package-only refactor.
