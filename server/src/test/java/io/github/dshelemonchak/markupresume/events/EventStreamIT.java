package io.github.dshelemonchak.markupresume.events;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.application.ApplicationDraft;
import io.github.dshelemonchak.markupresume.application.ApplicationService;
import io.github.dshelemonchak.markupresume.session.SessionAuthenticationFilter;
import io.github.dshelemonchak.markupresume.session.SessionTokens;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** What GET /api/v1/events sends, as the Node app's event stream sends it: only to the streams of one owner. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class EventStreamIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final String EVENT_LINE = "event:";
    private static final String ALEX_TOKEN = "A".repeat(43);
    private static final String BOB_TOKEN = "B".repeat(43);

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    @Autowired
    ApplicationService applicationService;

    private final List<BufferedReader> openStreams = new ArrayList<>();

    @BeforeEach
    void twoUsersWithACvEach() {
        jdbc.update("delete from applications");
        jdbc.update("delete from resumes");
        jdbc.update("delete from users");
        signIn("Alex", ALEX_TOKEN, "senior-angular");
        signIn("Bob", BOB_TOKEN, "bobs-cv");
    }

    @AfterEach
    void closeTheStreams() throws IOException {
        for (BufferedReader stream : openStreams) {
            stream.close();
        }
    }

    @Test
    void saysAtOnceThatTheStreamIsOpen() throws Exception {
        assertThat(nextEvent(openStream(ALEX_TOKEN))).isEqualTo("ready");
    }

    @Test
    void sendsAChangeWhenACvOfTheUserIsPinned() throws Exception {
        BufferedReader stream = openStream(ALEX_TOKEN);
        assertThat(nextEvent(stream)).isEqualTo("ready");

        pin(ALEX_TOKEN, "senior-angular");

        assertThat(nextEvent(stream)).isEqualTo("resume-changed");
    }

    @Test
    void sendsNothingAboutAnotherUsersCv() throws Exception {
        BufferedReader alexStream = openStream(ALEX_TOKEN);
        BufferedReader bobStream = openStream(BOB_TOKEN);
        assertThat(nextEvent(alexStream)).isEqualTo("ready");
        assertThat(nextEvent(bobStream)).isEqualTo("ready");

        pin(BOB_TOKEN, "bobs-cv");

        // Bob has his change, so it has been sent: whatever Alex's stream holds now is all it is going to get.
        assertThat(nextEvent(bobStream)).isEqualTo("resume-changed");
        assertThat(alexStream.ready()).isFalse();
    }

    @Test
    void sendsAChangeOnlyToTheOwnerOfImportedApplications() throws Exception {
        BufferedReader alexStream = openStream(ALEX_TOKEN);
        BufferedReader bobStream = openStream(BOB_TOKEN);
        assertThat(nextEvent(alexStream)).isEqualTo("ready");
        assertThat(nextEvent(bobStream)).isEqualTo("ready");
        UUID alex = jdbc.queryForObject("select id from users where name = 'Alex'", UUID.class);
        UUID bob = jdbc.queryForObject("select id from users where name = 'Bob'", UUID.class);
        ApplicationDraft row = new ApplicationDraft(
                "Acme", "Dev", null, null, "2026-03-05", null, null, null, null, null, null, null, null);

        applicationService.importApplications(alex, List.of(row));
        assertThat(nextEvent(alexStream)).isEqualTo("applications-changed");

        applicationService.importApplications(alex, List.of(row));
        applicationService.importApplications(bob, List.of(row));
        assertThat(nextEvent(bobStream)).isEqualTo("applications-changed");
        assertThat(alexStream.ready()).isFalse();
    }

    private BufferedReader openStream(String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/events"))
                .header("Cookie", SessionAuthenticationFilter.SESSION_COOKIE + "=" + token)
                .build();
        HttpResponse<InputStream> response =
                HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofInputStream());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("text/event-stream");
        BufferedReader stream = new BufferedReader(new InputStreamReader(response.body(), UTF_8));
        openStreams.add(stream);
        return stream;
    }

    /**
     * The name of the next event the stream sends; blocks until it arrives. The whole event is read, up to the
     * empty line that ends it, so that nothing of it is left buffered.
     */
    private static String nextEvent(BufferedReader stream) throws IOException {
        String event = null;
        for (String line = stream.readLine(); line != null; line = stream.readLine()) {
            if (line.startsWith(EVENT_LINE)) {
                event = line.substring(EVENT_LINE.length()).trim();
            } else if (line.isEmpty() && event != null) {
                return event;
            }
        }
        return null;
    }

    private void pin(String token, String slug) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/v1/resumes/" + slug + "/pin"))
                .header("Cookie", SessionAuthenticationFilter.SESSION_COOKIE + "=" + token)
                .header("Origin", "http://localhost:4200")
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
    }

    /** A signed-in user with one CV, written the way the Node app writes it. */
    private void signIn(String name, String token, String slug) {
        UUID userId = jdbc.queryForObject("insert into users (name) values (?) returning id", UUID.class, name);
        jdbc.update(
                "insert into sessions (user_id, token_hash, last_seen_at, expires_at) values (?, ?, ?, ?)",
                userId,
                SessionTokens.hash(token).orElseThrow(),
                Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now().plus(Duration.ofDays(30))));
        UUID resumeId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            jdbc.update("""
                    insert into resumes (id, owner_id, slug, title, current_revision_id)
                    values (?, ?, ?, ?, ?)
                    """, resumeId, userId, slug, name + "'s CV", revisionId);
            jdbc.update("""
                    insert into resume_revisions (id, resume_id, number, author, kind, content, content_bytes,
                        template_name, template_version)
                    values (?, ?, 1, 'system', 'write', '{}', 2, 'classic', '1.0.0')
                    """, revisionId, resumeId);
        });
    }
}
