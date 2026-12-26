package io.github.dshelemonchak.markupresume.user;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.session.SessionAuthenticationFilter;
import io.github.dshelemonchak.markupresume.session.SessionTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class UserSettingsRouteIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final String TOKEN = "A".repeat(43);
    private static final String OTHER_TOKEN = "B".repeat(43);

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void twoSignedInUsers() {
        jdbc.update("delete from users");
        signIn("Alex", TOKEN);
        signIn("Sam", OTHER_TOKEN);
    }

    @Test
    void answersClassicUntilTheUserChooses() throws Exception {
        HttpResponse<String> response = get(TOKEN);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"defaultTemplate\":\"classic\"}");
    }

    @Test
    void storesTheChosenTemplateForThisUserOnly() throws Exception {
        HttpResponse<String> response = put("{\"defaultTemplate\":\"modern\"}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"defaultTemplate\":\"modern\"}");
        assertThat(get(TOKEN).body()).isEqualTo("{\"defaultTemplate\":\"modern\"}");
        assertThat(get(OTHER_TOKEN).body()).isEqualTo("{\"defaultTemplate\":\"classic\"}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"defaultTemplate\":\"unknown\"}", "{\"defaultTemplate\":null}", "{}"})
    void refusesATemplateThatDoesNotExist(String body) throws Exception {
        HttpResponse<String> response = put(body);

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(response.body()).isEqualTo("{\"error\":\"unknown-template\"}");
        assertThat(get(TOKEN).body()).isEqualTo("{\"defaultTemplate\":\"classic\"}");
    }

    private HttpResponse<String> get(String token) throws Exception {
        return send(request(token).build());
    }

    private HttpResponse<String> put(String body) throws Exception {
        return send(request(TOKEN)
                .header("Origin", "http://localhost:4200")
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(body))
                .build());
    }

    private HttpRequest.Builder request(String token) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/user/settings"))
                .header("Cookie", SessionAuthenticationFilter.SESSION_COOKIE + "=" + token);
    }

    private static HttpResponse<String> send(HttpRequest request) throws Exception {
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private void signIn(String name, String token) {
        UUID userId = jdbc.queryForObject("insert into users (name) values (?) returning id", UUID.class, name);
        jdbc.update(
                "insert into sessions (user_id, token_hash, last_seen_at, expires_at) values (?, ?, ?, ?)",
                userId,
                SessionTokens.hash(token).orElseThrow(),
                Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now().plus(Duration.ofDays(30))));
    }
}
