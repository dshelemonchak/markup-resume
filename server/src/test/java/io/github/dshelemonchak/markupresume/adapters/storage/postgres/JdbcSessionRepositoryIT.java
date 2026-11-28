package io.github.dshelemonchak.markupresume.adapters.storage.postgres;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.domain.session.Session;
import io.github.dshelemonchak.markupresume.domain.session.SessionRepository;
import io.github.dshelemonchak.markupresume.domain.user.User;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The sessions the Node app writes, read back from Postgres. */
@SpringBootTest
@Testcontainers
class JdbcSessionRepositoryIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final Instant NOW = Instant.parse("2026-11-02T10:00:00Z");

    @Autowired
    SessionRepository sessions;

    @Autowired
    JdbcTemplate jdbc;

    private UUID userId;
    private byte[] tokenHash;

    @BeforeEach
    void signInAUser() {
        jdbc.update("delete from users");
        userId = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
        tokenHash = hash((byte) 1);
    }

    @Test
    void findsAnActiveSessionWithItsUser() {
        UUID id = createSession(tokenHash, NOW, NOW.plus(Duration.ofDays(30)));

        Optional<Session> found = sessions.findActive(tokenHash, NOW, NOW.minus(Duration.ofDays(7)));

        assertThat(found).contains(new Session(id, new User(userId, "Alex"), NOW));
    }

    @Test
    void findsNoSessionForAnUnknownTokenHash() {
        createSession(tokenHash, NOW, NOW.plus(Duration.ofDays(30)));

        assertThat(sessions.findActive(hash((byte) 2), NOW, NOW.minus(Duration.ofDays(7))))
                .isEmpty();
    }

    @Test
    void findsNoSessionThatHasExpired() {
        createSession(tokenHash, NOW, NOW);

        assertThat(sessions.findActive(tokenHash, NOW, NOW.minus(Duration.ofDays(7))))
                .isEmpty();
    }

    @Test
    void findsNoSessionLastSeenBeforeTheIdleCutoff() {
        Instant idleSince = NOW.minus(Duration.ofDays(7));
        createSession(tokenHash, idleSince.minusMillis(1), NOW.plus(Duration.ofDays(30)));

        assertThat(sessions.findActive(tokenHash, NOW, idleSince)).isEmpty();
    }

    @Test
    void recordsActivity() {
        UUID id = createSession(tokenHash, NOW.minus(Duration.ofDays(1)), NOW.plus(Duration.ofDays(30)));

        sessions.touch(id, NOW);

        assertThat(sessions.findActive(tokenHash, NOW, NOW.minus(Duration.ofDays(7))))
                .map(Session::lastSeenAt)
                .contains(NOW);
    }

    private UUID createSession(byte[] token, Instant lastSeenAt, Instant expiresAt) {
        return jdbc.queryForObject(
                """
                insert into sessions (user_id, token_hash, last_seen_at, expires_at)
                values (?, ?, ?, ?) returning id
                """, UUID.class, userId, token, Timestamp.from(lastSeenAt), Timestamp.from(expiresAt));
    }

    private static byte[] hash(byte fill) {
        byte[] bytes = new byte[32];
        Arrays.fill(bytes, fill);
        return bytes;
    }
}
