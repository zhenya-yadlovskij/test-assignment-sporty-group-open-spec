package com.sportygroup.f1betting.repository.bet;

import com.sportygroup.f1betting.repository.bet.BetPlacementRepository;
import com.sportygroup.f1betting.exceptions.bet.BetPlacementConflictException;
import com.sportygroup.f1betting.exceptions.bet.BetResourceNotFoundException;
import com.sportygroup.f1betting.exceptions.bet.InsufficientFundsException;
import com.sportygroup.f1betting.service.bet.ValidatedBet;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.util.Optional;
import java.util.UUID;

/** JDBC implementation of bet placement persistence and row locking. */
@Repository
public class JdbcBetPlacementRepository implements BetPlacementRepository {
    /** Executes placement queries against the configured data source. */
    private final JdbcTemplate jdbc;

    /** Creates the repository for the supplied data source. */
    public JdbcBetPlacementRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    /** Checks for the user's balance row. */
    @Override
    public boolean userExists(UUID userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM user_balances WHERE user_id = ?)",
                Boolean.class, userId));
    }

    /** Resolves the internal event identifier from its public document identifier. */
    @Override
    public Optional<UUID> eventId(UUID eventDocumentId) {
        return jdbc.query("SELECT id FROM events WHERE document_id = ?",
                (rs, row) -> rs.getObject("id", UUID.class), eventDocumentId)
                .stream().findFirst();
    }

    /** Checks whether the driver is in the event's persisted roster. */
    @Override
    public boolean participantExists(UUID eventId, int driverNumber) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM event_participants
                    WHERE event_id = ? AND driver_number = ?
                )
                """, Boolean.class, eventId, driverNumber));
    }

    /** Locks the event row or rejects an unknown public identifier. */
    @Override
    public UUID lockEvent(UUID eventDocumentId) {
        return jdbc.query("""
                SELECT id FROM events WHERE document_id = ? FOR UPDATE
                """, (rs, row) -> rs.getObject("id", UUID.class), eventDocumentId)
                .stream().findFirst()
                .orElseThrow(() -> new BetResourceNotFoundException("Unknown event"));
    }

    /** Rejects a cancelled event or an event with an outcome. */
    @Override
    public void assertEventOpen(UUID eventId) {
        Boolean cancelled = jdbc.queryForObject(
                "SELECT cancelled FROM events WHERE id = ?", Boolean.class, eventId);
        if (Boolean.TRUE.equals(cancelled)) {
            throw new BetPlacementConflictException("Event is not open for betting");
        }
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM outcomes WHERE event_id = ?)", Boolean.class, eventId))) {
            throw new BetPlacementConflictException("Event outcome has already been recorded");
        }
    }

    /** Loads the previous bet for the user's idempotency key, if any. */
    @Override
    public StoredBet findByIdempotencyKey(UUID userId, String idempotencyKey) {
        return jdbc.query("""
                SELECT b.document_id, e.document_id AS event_document_id, b.user_id,
                       b.driver_number, b.stake_cents, b.accepted_odds, b.quote_token,
                       b.balance_after_cents
                FROM bets b JOIN events e ON e.id = b.event_id
                WHERE b.user_id = ? AND b.idempotency_key = ?
                """, rs -> rs.next() ? new StoredBet(
                        rs.getObject("document_id", UUID.class),
                        rs.getObject("event_document_id", UUID.class),
                        rs.getObject("user_id", UUID.class),
                        rs.getInt("driver_number"),
                        rs.getLong("stake_cents"),
                        rs.getInt("accepted_odds"),
                        rs.getString("quote_token"),
                        rs.getLong("balance_after_cents")) : null,
                userId, idempotencyKey);
    }

    /** Locks and reads the user's balance, rejecting an unknown user. */
    @Override
    public long lockBalance(UUID userId) {
        return jdbc.query("""
                SELECT balance_cents FROM user_balances WHERE user_id = ? FOR UPDATE
                """, rs -> {
            if (!rs.next()) {
                throw new BetResourceNotFoundException("Unknown user");
            }
            return rs.getLong("balance_cents");
        }, userId);
    }

    /** Inserts the validated placement and returns its generated document identifier. */
    @Override
    public UUID insertBet(ValidatedBet bet, String idempotencyKey, long balanceAfterCents) {
        return jdbc.queryForObject("""
                INSERT INTO bets (user_id, event_id, driver_number, stake_cents, accepted_odds,
                                  idempotency_key, quote_token, balance_after_cents)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING document_id
                """, UUID.class, bet.userId(), bet.eventId(), bet.driverNumber(), bet.stakeCents(),
                bet.odds(), idempotencyKey, bet.quoteToken(), balanceAfterCents);
    }

    /** Debits the stake if sufficient balance remains, otherwise reports insufficient funds. */
    @Override
    public void debit(UUID userId, long stakeCents) {
        int rows = jdbc.update("""
                UPDATE user_balances
                SET balance_cents = balance_cents - ?, updated_at = CURRENT_TIMESTAMP
                WHERE user_id = ? AND balance_cents >= ?
                """, stakeCents, userId, stakeCents);
        if (rows != 1) {
            throw new InsufficientFundsException();
        }
    }
}
