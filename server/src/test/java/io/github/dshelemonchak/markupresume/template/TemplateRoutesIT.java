package io.github.dshelemonchak.markupresume.template;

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
import org.junit.jupiter.api.Test;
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
class TemplateRoutesIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final String TOKEN = "A".repeat(43);

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void listsEveryTemplateWithTheSectionsItAccepts() throws Exception {
        UUID alex = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
        jdbc.update(
                "insert into sessions (user_id, token_hash, last_seen_at, expires_at) values (?, ?, ?, ?)",
                alex,
                SessionTokens.hash(TOKEN).orElseThrow(),
                Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now().plus(Duration.ofDays(30))));

        HttpResponse<String> response = get(SessionAuthenticationFilter.SESSION_COOKIE + "=" + TOKEN);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .isEqualTo("[{\"name\":\"classic\",\"sections\":"
                        + "[\"summary\",\"skills\",\"education\",\"experience\",\"languages\"]},"
                        + "{\"name\":\"dev-classic\",\"sections\":"
                        + "[\"summary\",\"skills\",\"education\",\"experience\",\"projects\",\"languages\"]}]");
    }

    @Test
    void answers401WhenSignedOut() throws Exception {
        assertThat(get("").statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> get(String cookie) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/templates"))
                .header("Cookie", cookie)
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }
}
