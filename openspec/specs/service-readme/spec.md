# service-readme Specification

## Purpose

TBD

## Requirements

### Requirement: Provide service-focused startup instructions

The root README SHALL introduce the F1 betting service without template-related sections and document both Docker Compose and manual Maven startup, prerequisites, readiness, demo users, credential handling, shutdown, and data persistence. Instructions SHALL agree with the existing startup specification.

#### Scenario: Start the service
- **WHEN** a reader follows either documented startup path with its prerequisites
- **THEN** the README provides the commands and configuration needed to start the service and check readiness

### Requirement: Document the supported betting workflow

The README SHALL provide concrete, consistent request examples for listing events and selecting a driver quote, placing a bet with a demo user and idempotency key, and submitting an outcome with the outcome credential. It SHALL explain how to transfer dynamic IDs and quote values between requests, expected responses and balance effects, and link to the OpenAPI contract. Examples SHALL not embed real credentials.

#### Scenario: Follow the betting walkthrough
- **WHEN** a reader follows the documented requests against an eligible historical event
- **THEN** the reader can identify the event, driver, and quote; submit a wager; and submit a finished event's outcome using the appropriate credential

#### Scenario: Handle provider unavailability
- **WHEN** OpenF1 is unavailable
- **THEN** the README distinguishes service readiness from live catalog availability and explains that the walkthrough depends on provider data
