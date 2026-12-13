## 1. Service documentation

- [ ] 1.1 Replace template-focused README sections with a concise F1 betting service introduction; retain and clarify both existing startup paths, prerequisites, readiness, demo users, safe credentials, shutdown, and persistence.
- [ ] 1.2 Add concrete catalog, bet, and outcome request examples consistent with `openapi/openapi.yaml`, explaining dynamic values, idempotency, credential retrieval, expected results, and provider availability.

## 2. Verification

- [ ] 2.1 Check README commands and request examples against Compose configuration, the API contract, and the startup specification; exercise the documented flow when prerequisites and the provider are available, and report any unverified steps.
- [ ] 2.2 Verify no template sections or real secrets remain and that changes to implementation files are limited to `README.md`.
- [ ] 2.3 Run `openspec validate improve-service-readme --type change --strict` before archive.
