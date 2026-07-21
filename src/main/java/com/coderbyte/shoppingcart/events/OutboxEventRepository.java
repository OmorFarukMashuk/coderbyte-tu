package com.coderbyte.shoppingcart.events;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public class OutboxEventRepository {

    private final JdbcTemplate jdbcTemplate;

    public OutboxEventRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void save(UUID id, String type, String aggregateId, Instant occurredAt, String payload) {
        jdbcTemplate.update("""
                        INSERT INTO outbox_events
                            (id, event_type, aggregate_id, occurred_at, payload)
                        VALUES (?, ?, ?, ?, ?)
                        """,
                id, type, aggregateId, Timestamp.from(occurredAt), payload);
    }

    public List<OutboxEvent> findUnpublished(int limit) {
        return jdbcTemplate.query("""
                SELECT id, event_type, aggregate_id, occurred_at, payload
                FROM outbox_events
                WHERE published_at IS NULL
                ORDER BY occurred_at, id
                LIMIT ?
                """, this::mapRow, limit);
    }

    public void markPublished(UUID id, Instant publishedAt) {
        jdbcTemplate.update("""
                        UPDATE outbox_events
                        SET published_at = ?
                        WHERE id = ? AND published_at IS NULL
                        """,
                Timestamp.from(publishedAt), id);
    }

    private OutboxEvent mapRow(ResultSet rs, int rowNumber) throws SQLException {
        return new OutboxEvent(
                rs.getObject("id", UUID.class),
                rs.getString("event_type"),
                rs.getString("aggregate_id"),
                rs.getTimestamp("occurred_at").toInstant(),
                rs.getString("payload")
        );
    }
}
