package io.github.dshelemonchak.markupresume.oauth;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Deletes the authorizations of Spring Authorization Server that ended more than {@link #RETENTION} ago, as the Node
 * app's purge-ended-records did with its codes and tokens. An authorization ends with the last of its tokens: the
 * refresh token, else the access token, else the code; one left on the consent page has none and ends as it begins.
 * A used refresh token stays with its authorization until then, so a late reuse is still caught.
 */
@Component
class EndedAuthorizations {

    /** As the Node app kept them (ENDED_RECORD_RETENTION_MS). */
    static final Duration RETENTION = Duration.ofDays(7);

    private final JdbcOperations jdbc;
    private final Clock clock;

    EndedAuthorizations(JdbcOperations jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    // On the hour rather than at start: a starting context, tests with mocked repositories included, runs nothing.
    @Scheduled(cron = "0 0 * * * *")
    void deleteEnded() {
        jdbc.update("""
                delete from oauth2_authorization
                where coalesce(refresh_token_expires_at, access_token_expires_at, authorization_code_expires_at,
                               created_at) < ?
                """, Timestamp.from(clock.instant().minus(RETENTION)));
    }
}
