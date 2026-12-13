package com.sportygroup.f1betting.repository.outcome;

import com.sportygroup.f1betting.exceptions.bet.BetResourceNotFoundException;
import com.sportygroup.f1betting.repository.outcome.OutcomeRepository;
import com.sportygroup.f1betting.service.outcome.OutcomeResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** JDBC implementation of event outcome recording and settlement. */
@Repository
public class JdbcOutcomeRepository implements OutcomeRepository {
    /** Executes outcome and settlement queries. */
    private final JdbcTemplate jdbc;

    /** Creates the repository for the supplied data source. */
    public JdbcOutcomeRepository(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    /** Locks and reads the event state needed for settlement. */
    @Override
    public LockedEvent lockEvent(UUID eventDocumentId) {
        return jdbc.query("""
                SELECT id, ends_at, cancelled FROM events WHERE document_id = ? FOR UPDATE
                """, rs -> {
            if (!rs.next()) {
                throw new BetResourceNotFoundException("Unknown event");
            }
            Timestamp endsAt = rs.getTimestamp("ends_at");
            return new LockedEvent(rs.getObject("id", UUID.class),
                    endsAt == null ? null : endsAt.toInstant(), rs.getBoolean("cancelled"));
        }, eventDocumentId);
    }

    /** Loads a previously recorded outcome and its settlement totals. */
    @Override
    public OutcomeResult findOutcome(UUID eventId) {
        return jdbc.query("""
                SELECT e.document_id, o.winning_driver_number, o.won_bet_count,
                       o.lost_bet_count, o.total_payout_cents
                FROM outcomes o JOIN events e ON e.id = o.event_id
                WHERE o.event_id = ?
                """, rs -> rs.next() ? new OutcomeResult(
                        rs.getObject("document_id", UUID.class),
                        rs.getInt("winning_driver_number"),
                        rs.getInt("won_bet_count"),
                        rs.getInt("lost_bet_count"),
                        rs.getLong("total_payout_cents")) : null,
                eventId);
    }

    /** Checks whether the proposed winner belongs to the stored roster. */
    @Override
    public boolean participantExists(UUID eventId, int driverNumber) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM event_participants
                               WHERE event_id = ? AND driver_number = ?)
                """, Boolean.class, eventId, driverNumber));
    }

    /** Inserts a new outcome with zero initial settlement totals. */
    @Override
    public OutcomeResult insertOutcome(UUID eventId, UUID eventDocumentId, int winningDriverNumber) {
        jdbc.update("""
                INSERT INTO outcomes (event_id, winning_driver_number, won_bet_count,
                                      lost_bet_count, total_payout_cents)
                VALUES (?, ?, 0, 0, 0)
                """, eventId, winningDriverNumber);
        return new OutcomeResult(eventDocumentId, winningDriverNumber, 0, 0, 0);
    }

    /** Settles pending bets, credits winners and updates outcome totals. */
    @Override
    public OutcomeResult settlePendingBets(UUID eventId, int winningDriverNumber) {
        var pending = jdbc.query("""
                SELECT user_id, driver_number, stake_cents, accepted_odds
                FROM bets WHERE event_id = ? AND status = 'pending'
                """, (rs, row) -> new PendingBet(
                rs.getObject("user_id", UUID.class),
                rs.getInt("driver_number"),
                rs.getLong("stake_cents"),
                rs.getInt("accepted_odds")), eventId);

        var users = pending.stream().map(PendingBet::userId).distinct()
                .sorted(Comparator.naturalOrder()).toList();
        for (var userId : users) {
            jdbc.queryForObject("SELECT user_id FROM user_balances WHERE user_id = ? FOR UPDATE",
                    UUID.class, userId);
        }

        int won = 0;
        int lost = 0;
        long totalPayout = 0;
        Map<UUID, Long> creditsByUser = new HashMap<>();
        for (var bet : pending) {
            if (bet.driverNumber() == winningDriverNumber) {
                won++;
                long payout = Math.multiplyExact(bet.stakeCents(), bet.acceptedOdds());
                totalPayout = Math.addExact(totalPayout, payout);
                creditsByUser.merge(bet.userId(), payout, Math::addExact);
            } else {
                lost++;
            }
        }

        jdbc.update("""
                UPDATE bets SET status = CASE WHEN driver_number = ? THEN 'won' ELSE 'lost' END
                WHERE event_id = ? AND status = 'pending'
                """, winningDriverNumber, eventId);
        for (var entry : creditsByUser.entrySet()) {
            jdbc.update("""
                    UPDATE user_balances
                    SET balance_cents = balance_cents + ?, updated_at = CURRENT_TIMESTAMP
                    WHERE user_id = ?
                    """, entry.getValue(), entry.getKey());
        }
        jdbc.update("""
                UPDATE outcomes
                SET won_bet_count = ?, lost_bet_count = ?, total_payout_cents = ?
                WHERE event_id = ?
                """, won, lost, totalPayout, eventId);

        final int wonCount = won;
        final int lostCount = lost;
        final long payoutCents = totalPayout;
        return jdbc.queryForObject("""
                SELECT document_id FROM events WHERE id = ?
                """, (rs, row) -> new OutcomeResult(
                rs.getObject("document_id", UUID.class), winningDriverNumber,
                wonCount, lostCount, payoutCents),
                eventId);
    }

    /**
     * Pending bet fields required to calculate settlement.
     * @param userId user whose balance may be credited
     * @param driverNumber selected driver
     * @param stakeCents stake in EUR cents
     * @param acceptedOdds odds accepted at placement
     */
    private record PendingBet(UUID userId, int driverNumber, long stakeCents, int acceptedOdds) {}
}
