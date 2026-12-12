CREATE TABLE user_balances (
    user_id UUID PRIMARY KEY,
    balance_cents BIGINT NOT NULL CHECK (balance_cents >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Demo user 1: 00000000-0000-4000-8000-000000000001
-- Demo user 2: 00000000-0000-4000-8000-000000000002
-- Ignore pre-existing IDs so applying provisioning never resets a balance.
INSERT INTO user_balances (user_id, balance_cents)
VALUES
    ('00000000-0000-4000-8000-000000000001', 10000),
    ('00000000-0000-4000-8000-000000000002', 10000)
ON CONFLICT (user_id) DO NOTHING;

CREATE TABLE events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id UUID NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    provider_namespace TEXT NOT NULL CHECK (length(btrim(provider_namespace)) > 0),
    provider_session_key TEXT NOT NULL CHECK (length(btrim(provider_session_key)) > 0),
    session_type TEXT NOT NULL CHECK (length(btrim(session_type)) > 0),
    season_year INTEGER NOT NULL CHECK (season_year > 0),
    country TEXT NOT NULL CHECK (length(btrim(country)) > 0),
    starts_at TIMESTAMPTZ,
    ends_at TIMESTAMPTZ,
    cancelled BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_events_provider_identity UNIQUE (provider_namespace, provider_session_key)
);

CREATE TABLE event_participants (
    event_id UUID NOT NULL REFERENCES events(id) ON DELETE CASCADE,
    driver_number INTEGER NOT NULL CHECK (driver_number > 0),
    full_name TEXT NOT NULL CHECK (length(btrim(full_name)) > 0),
    PRIMARY KEY (event_id, driver_number)
);

CREATE TABLE bets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id UUID NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES user_balances(user_id),
    event_id UUID NOT NULL,
    driver_number INTEGER NOT NULL,
    stake_cents BIGINT NOT NULL CHECK (stake_cents > 0),
    accepted_odds SMALLINT NOT NULL CHECK (accepted_odds IN (2, 3, 4)),
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'won', 'lost')),
    idempotency_key TEXT NOT NULL CHECK (length(btrim(idempotency_key)) > 0),
    quote_token TEXT NOT NULL,
    balance_after_cents BIGINT NOT NULL CHECK (balance_after_cents >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_bets_event_participant
        FOREIGN KEY (event_id, driver_number)
        REFERENCES event_participants(event_id, driver_number),
    CONSTRAINT uq_bets_user_idempotency UNIQUE (user_id, idempotency_key)
);

CREATE INDEX ix_bets_event_status ON bets (event_id, status);
CREATE INDEX ix_bets_user_created ON bets (user_id, created_at DESC);

CREATE TABLE outcomes (
    event_id UUID PRIMARY KEY REFERENCES events(id),
    winning_driver_number INTEGER NOT NULL,
    won_bet_count INTEGER NOT NULL CHECK (won_bet_count >= 0),
    lost_bet_count INTEGER NOT NULL CHECK (lost_bet_count >= 0),
    total_payout_cents BIGINT NOT NULL CHECK (total_payout_cents >= 0),
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_outcomes_winning_participant
        FOREIGN KEY (event_id, winning_driver_number)
        REFERENCES event_participants(event_id, driver_number)
);
