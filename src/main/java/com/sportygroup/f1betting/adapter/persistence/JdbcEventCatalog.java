package com.sportygroup.f1betting.adapter.persistence;

import com.sportygroup.f1betting.application.catalog.CatalogQuery;
import com.sportygroup.f1betting.application.catalog.EventCatalog;
import com.sportygroup.f1betting.application.provider.ProviderParticipant;
import com.sportygroup.f1betting.application.provider.ProviderSession;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcEventCatalog implements EventCatalog {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    public JdbcEventCatalog(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @Override
    public void discover(String providerNamespace, ProviderSession session) {
        jdbc.update("""
                INSERT INTO events (provider_namespace, provider_session_key, session_type, session_name,
                                    season_year, country, starts_at, ends_at, cancelled)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (provider_namespace, provider_session_key) DO UPDATE SET
                    session_type = EXCLUDED.session_type,
                    session_name = EXCLUDED.session_name,
                    season_year = EXCLUDED.season_year,
                    country = EXCLUDED.country,
                    starts_at = EXCLUDED.starts_at,
                    ends_at = EXCLUDED.ends_at,
                    cancelled = EXCLUDED.cancelled
                """, providerNamespace, session.providerSessionKey(), session.sessionType(), session.sessionName(),
                session.year(), session.country(), timestamp(session.startsAt()), timestamp(session.endsAt()),
                session.cancelled());
    }

    @Override
    public CatalogSelection select(CatalogQuery query, java.time.Instant asOf) {
        var predicates = new StringBuilder(" WHERE e.cancelled = FALSE AND e.ends_at <= ?");
        var args = new java.util.ArrayList<Object>();
        args.add(timestamp(asOf));
        if (query.sessionType() != null) {
            predicates.append(" AND lower(e.session_type) = lower(?)");
            args.add(query.sessionType());
        }
        if (query.year() != null) {
            predicates.append(" AND e.season_year = ?");
            args.add(query.year());
        }
        if (query.country() != null) {
            predicates.append(" AND lower(e.country) = lower(?)");
            args.add(query.country());
        }
        long total = jdbc.queryForObject("SELECT count(*) FROM events e" + predicates, Long.class, args.toArray());
        args.add(query.pageSize());
        args.add((long) (query.page() - 1) * query.pageSize());
        var rows = jdbc.query("""
                SELECT e.id, e.document_id, e.session_name, e.session_type, e.season_year, e.country,
                       e.starts_at, e.ends_at, e.provider_session_key, e.cancelled,
                       (o.event_id IS NOT NULL) AS has_outcome
                FROM events e LEFT JOIN outcomes o ON o.event_id = e.id
                """ + predicates
                + " ORDER BY e.ends_at DESC, e.document_id ASC LIMIT ? OFFSET ?", (rs, row) ->
                new CatalogRecord(
                        rs.getObject("id", UUID.class), rs.getObject("document_id", UUID.class), rs.getString("session_name"),
                        rs.getString("session_type"), rs.getInt("season_year"), rs.getString("country"),
                        instant(rs.getTimestamp("starts_at")), instant(rs.getTimestamp("ends_at")),
                        rs.getString("provider_session_key"),
                        rs.getBoolean("cancelled"), rs.getBoolean("has_outcome")), args.toArray());
        return new CatalogSelection(rows, total);
    }

    @Override
    public Optional<List<ProviderParticipant>> findRoster(UUID eventId) {
        var rows = jdbc.query("""
                SELECT driver_number, full_name FROM event_participants
                WHERE event_id = ? ORDER BY driver_number
                """, (rs, row) -> new ProviderParticipant(rs.getInt("driver_number"), rs.getString("full_name")),
                eventId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows);
    }

    @Override
    public List<ProviderParticipant> persistRosterIfAbsent(
            UUID eventId, List<ProviderParticipant> participants) {
        if (participants.isEmpty()) {
            return List.of();
        }
        return transactions.execute(status -> {
            jdbc.queryForObject("SELECT id FROM events WHERE id = ? FOR UPDATE", UUID.class, eventId);
            var existing = findRoster(eventId);
            if (existing.isPresent()) {
                return existing.get();
            }
            jdbc.batchUpdate("INSERT INTO event_participants (event_id, driver_number, full_name) VALUES (?, ?, ?)",
                    new BatchPreparedStatementSetter() {
                        @Override
                        public void setValues(java.sql.PreparedStatement ps, int index) throws java.sql.SQLException {
                            var participant = participants.get(index);
                            ps.setObject(1, eventId);
                            ps.setInt(2, participant.number());
                            ps.setString(3, participant.fullName());
                        }

                        @Override
                        public int getBatchSize() {
                            return participants.size();
                        }
                    });
            return participants;
        });
    }

    @Override
    public boolean hasOutcome(UUID eventId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM outcomes WHERE event_id = ?)", Boolean.class, eventId));
    }

    private static Timestamp timestamp(java.time.Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static java.time.Instant instant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
