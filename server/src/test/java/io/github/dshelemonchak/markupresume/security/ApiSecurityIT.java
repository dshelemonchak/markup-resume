package io.github.dshelemonchak.markupresume.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.dshelemonchak.markupresume.session.SessionAuthenticationFilter;
import io.github.dshelemonchak.markupresume.session.SessionTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Who the running server lets into the API, against the sessions the Node app writes. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class ApiSecurityIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final String TOKEN = "A".repeat(43);
    private static final String UNAUTHENTICATED = "{\"error\":\"unauthenticated\"}";

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ApplicationContext context;

    private UUID userId;

    @BeforeEach
    void signInAUser() {
        jdbc.update("delete from users");
        userId = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
    }

    @Test
    void takesTheApiNowhereWithoutASessionCookie() throws Exception {
        HttpResponse<String> response = get("/api/v1/user", null);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.body()).isEqualTo(UNAUTHENTICATED);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json;charset=UTF-8");
    }

    @Test
    void letsALiveSessionPastAuthentication() throws Exception {
        createSession(Instant.now(), Instant.now().plus(Duration.ofDays(30)));

        assertThat(get("/api/v1/user", TOKEN).statusCode()).isNotEqualTo(401);
    }

    @Test
    void refusesASessionThatHasExpired() throws Exception {
        createSession(Instant.now(), Instant.now().minusSeconds(1));

        assertThat(get("/api/v1/user", TOKEN).body()).isEqualTo(UNAUTHENTICATED);
    }

    @Test
    void refusesASessionIdleForLongerThanTheTimeout() throws Exception {
        Instant tooLongAgo = Instant.now().minus(Duration.ofDays(7)).minusSeconds(1);
        createSession(tooLongAgo, Instant.now().plus(Duration.ofDays(30)));

        assertThat(get("/api/v1/user", TOKEN).body()).isEqualTo(UNAUTHENTICATED);
    }

    @Test
    void refusesACookieThatIsNotASessionToken() throws Exception {
        createSession(Instant.now(), Instant.now().plus(Duration.ofDays(30)));

        assertThat(get("/api/v1/user", "not-a-token").body()).isEqualTo(UNAUTHENTICATED);
        assertThat(get("/api/v1/user", "B".repeat(43)).body()).isEqualTo(UNAUTHENTICATED);
    }

    @Test
    void recordsActivityOnlyWhenTheTouchIntervalHasPassed() throws Exception {
        Instant justNow = Instant.now().minus(Duration.ofMinutes(1));
        createSession(justNow, Instant.now().plus(Duration.ofDays(30)));
        get("/api/v1/user", TOKEN);
        assertThat(lastSeenAt()).isCloseTo(justNow, within(1, ChronoUnit.SECONDS));

        Instant longEnoughAgo = Instant.now().minus(Duration.ofMinutes(5));
        jdbc.update("update sessions set last_seen_at = ?", Timestamp.from(longEnoughAgo));
        get("/api/v1/user", TOKEN);
        assertThat(lastSeenAt()).isAfter(longEnoughAgo.plusSeconds(1));
    }

    @Test
    void looksUpNoSessionForTheStyleLibrary() throws Exception {
        Instant longEnoughAgo = Instant.now().minus(Duration.ofMinutes(5));
        createSession(longEnoughAgo, Instant.now().plus(Duration.ofDays(30)));

        get("/api/v1/icons/email.svg", TOKEN);

        assertThat(lastSeenAt()).isCloseTo(longEnoughAgo, within(1, ChronoUnit.SECONDS));
    }

    @Test
    void servesTheStyleLibraryWithoutASession() throws Exception {
        HttpResponse<String> response = get("/api/v1/icons/email.svg", null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("image/svg+xml");
    }

    @Test
    void answersHealthWithoutASession() throws Exception {
        assertThat(get("/api/health", null).statusCode()).isEqualTo(200);
    }

    @Test
    void keepsNoUsersOfItsOwn() {
        assertThat(context.getBeanNamesForType(UserDetailsService.class)).isEmpty();
    }

    private HttpResponse<String> get(String path, String sessionToken) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (sessionToken != null) {
            request.header("Cookie", SessionAuthenticationFilter.SESSION_COOKIE + "=" + sessionToken);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private void createSession(Instant lastSeenAt, Instant expiresAt) {
        jdbc.update(
                "insert into sessions (user_id, token_hash, last_seen_at, expires_at) values (?, ?, ?, ?)",
                userId,
                SessionTokens.hash(TOKEN).orElseThrow(),
                Timestamp.from(lastSeenAt),
                Timestamp.from(expiresAt));
    }

    private Instant lastSeenAt() {
        return jdbc.queryForObject("select last_seen_at from sessions", Timestamp.class)
                .toInstant();
    }
}
