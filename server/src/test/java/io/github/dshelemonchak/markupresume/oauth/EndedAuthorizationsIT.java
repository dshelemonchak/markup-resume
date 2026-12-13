package io.github.dshelemonchak.markupresume.oauth;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The hourly cleanup of SAS authorizations, on the schema Flyway builds. */
@SpringBootTest
@Testcontainers
class EndedAuthorizationsIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
    private static final Instant CUTOFF = NOW.minus(EndedAuthorizations.RETENTION);

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void noAuthorizations() {
        jdbc.update("delete from oauth2_authorization");
    }

    @Test
    void deletesAnAuthorizationOnlyWhenItsLastTokenEndedBeforeTheRetention() {
        authorization("refresh-ended-long-ago", null, CUTOFF.minusSeconds(1), CUTOFF.minus(Duration.ofDays(30)));
        authorization("refresh-ended-lately", null, CUTOFF.plusSeconds(1), CUTOFF.minus(Duration.ofDays(30)));
        authorization("access-ended-refresh-lives", null, NOW.plus(Duration.ofDays(20)), CUTOFF.minusSeconds(1));
        authorization("left-on-consent-long-ago", CUTOFF.minusSeconds(1), null, null);
        authorization("left-on-consent-lately", CUTOFF.plusSeconds(1), null, null);

        new EndedAuthorizations(jdbc, Clock.fixed(NOW, ZoneOffset.UTC)).deleteEnded();

        assertThat(jdbc.queryForList("select id from oauth2_authorization", String.class))
                .containsExactlyInAnyOrder(
                        "refresh-ended-lately", "access-ended-refresh-lives", "left-on-consent-lately");
    }

    private void authorization(String id, Instant createdAt, Instant refreshExpiresAt, Instant accessExpiresAt) {
        jdbc.update(
                "insert into oauth2_authorization (id, registered_client_id, principal_name, authorization_grant_type,"
                        + " created_at, refresh_token_expires_at, access_token_expires_at)"
                        + " values (?, 'client', 'user', 'authorization_code', ?, ?, ?)",
                id,
                Timestamp.from(createdAt == null ? NOW : createdAt),
                refreshExpiresAt == null ? null : Timestamp.from(refreshExpiresAt),
                accessExpiresAt == null ? null : Timestamp.from(accessExpiresAt));
    }
}
