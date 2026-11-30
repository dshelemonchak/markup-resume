package io.github.dshelemonchak.markupresume.error;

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
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The errors no route asks for: the running server answers them in the same shape as the routes themselves. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class ApiErrorsIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final String TOKEN = "A".repeat(43);

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void signInAUser() {
        jdbc.update("delete from users");
        UUID userId = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
        jdbc.update(
                "insert into sessions (user_id, token_hash, last_seen_at, expires_at) values (?, ?, ?, ?)",
                userId,
                SessionTokens.hash(TOKEN).orElseThrow(),
                Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now().plus(Duration.ofDays(30))));
    }

    @Test
    void answersARouteThatIsNotThere() throws Exception {
        HttpResponse<String> response = send("GET", "/api/v1/nowhere");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).isEqualTo("{\"error\":\"not-found\"}");
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json;charset=UTF-8");
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
    }

    @Test
    void answersAMethodTheRouteDoesNotTake() throws Exception {
        HttpResponse<String> response = send("POST", "/api/health");

        assertThat(response.statusCode()).isEqualTo(405);
        assertThat(response.body()).isEqualTo("{\"error\":\"method-not-allowed\"}");
        assertThat(response.headers().firstValue("Allow"))
                .hasValueSatisfying(allowed -> assertThat(allowed).contains("GET"));
    }

    @Test
    void answersABodyTypeTheRouteDoesNotTake() throws Exception {
        HttpResponse<String> response = send(request("/api/v1/accepting")
                .header("Content-Type", "text/plain")
                .POST(HttpRequest.BodyPublishers.ofString("plain words")));

        assertThat(response.statusCode()).isEqualTo(415);
        assertThat(response.body()).isEqualTo("{\"error\":\"invalid-request\"}");
    }

    @Test
    void leavesARefusalOfSecuritysToSecurity() throws Exception {
        HttpResponse<String> response = send("GET", "/api/v1/denied");

        assertThat(response.statusCode()).isEqualTo(403);
        assertThat(response.body()).isEqualTo("{\"error\":\"forbidden\"}");
    }

    @Test
    void saysNothingAboutARouteThatFails() throws Exception {
        HttpResponse<String> response = send("GET", "/api/v1/failing");

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"internal-error\"}");
    }

    @Test
    void answersTheServletErrorRouteItself() throws Exception {
        HttpResponse<String> response = send("GET", "/error");

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).isEqualTo("{\"error\":\"internal-error\"}");
    }

    private HttpResponse<String> send(String method, String path) throws Exception {
        return send(request(path).method(method, HttpRequest.BodyPublishers.noBody()));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Cookie", SessionAuthenticationFilter.SESSION_COOKIE + "=" + TOKEN)
                .header("Origin", "http://localhost:4200");
    }

    @TestConfiguration
    static class FailingRoute {

        @Bean
        FailingController failingController() {
            return new FailingController();
        }
    }

    @RestController
    static class FailingController {

        @GetMapping("/api/v1/failing")
        String fail() {
            throw new IllegalStateException("this route is only here to fail");
        }

        @GetMapping("/api/v1/denied")
        String denied() {
            throw new AccessDeniedException("as method security would raise it");
        }

        @PostMapping(path = "/api/v1/accepting", consumes = MediaType.APPLICATION_JSON_VALUE)
        String accept(@RequestBody Map<String, Object> body) {
            return "taken";
        }
    }
}
