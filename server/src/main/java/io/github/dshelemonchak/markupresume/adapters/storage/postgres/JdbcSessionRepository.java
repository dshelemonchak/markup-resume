package io.github.dshelemonchak.markupresume.adapters.storage.postgres;

import io.github.dshelemonchak.markupresume.domain.session.Session;
import io.github.dshelemonchak.markupresume.domain.session.SessionRepository;
import io.github.dshelemonchak.markupresume.domain.user.User;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Sign-in sessions in Postgres: the token's hash in a bytea column, never the token (ADR-0027). */
@Component
class JdbcSessionRepository implements SessionRepository {

    private final JdbcClient jdbc;

    JdbcSessionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Session> findActive(byte[] tokenHash, Instant now, Instant idleSince) {
        return jdbc.sql("""
                        select sessions.id, sessions.last_seen_at, users.id as user_id, users.name as user_name
                        from sessions
                        join users on users.id = sessions.user_id
                        where sessions.token_hash = ?
                          and sessions.expires_at > ?
                          and sessions.last_seen_at >= ?
                        """)
                .params(tokenHash, Timestamp.from(now), Timestamp.from(idleSince))
                .query((row, number) -> new Session(
                        row.getObject("id", UUID.class),
                        new User(row.getObject("user_id", UUID.class), row.getString("user_name")),
                        row.getTimestamp("last_seen_at").toInstant()))
                .optional();
    }

    @Override
    public void touch(UUID id, Instant at) {
        jdbc.sql("update sessions set last_seen_at = ? where id = ?")
                .params(Timestamp.from(at), id)
                .update();
    }
}
