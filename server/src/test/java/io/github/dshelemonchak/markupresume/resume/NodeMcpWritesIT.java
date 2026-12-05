package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** What the Node app's MCP server gets back from the internal write routes, with no session of its own. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class NodeMcpWritesIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    private UUID alex;
    private String exampleDocument;

    @BeforeEach
    void anOwnerWithoutCvs() throws IOException {
        jdbc.update("delete from resumes");
        jdbc.update("delete from users");
        alex = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
        exampleDocument = Files.readString(Path.of("../packages/styles/templates/classic/example.html"));
    }

    @Test
    void createsACvAndThenRefusesTheSameSlug() throws Exception {
        HttpResponse<String> created = post("/internal/resumes", newResume("senior-angular", exampleDocument));

        assertThat(created.statusCode()).isEqualTo(200);
        assertThat(created.body()).isEqualTo("{\"result\":\"created\"}");
        assertThat(post("/internal/resumes", newResume("senior-angular", exampleDocument))
                        .body())
                .isEqualTo("{\"result\":\"already-exists\"}");
        assertThat(jdbc.queryForObject("select author::text from resume_revisions", String.class))
                .isEqualTo("claude");
    }

    @Test
    void writesTheNextRevisionAndSaysWhatItWasBasedOn() throws Exception {
        post("/internal/resumes", newResume("senior-angular", exampleDocument));
        String changed = exampleDocument.replace("Alex Morgan", "Alexandra Morgan");

        HttpResponse<String> saved = post("/internal/resumes/senior-angular/document", document(changed));

        assertThat(saved.body())
                .isEqualTo("{\"result\":\"saved\",\"slug\":\"senior-angular\",\"number\":2,\"basedOn\":1,"
                        + "\"basedOnCurrent\":true}");
        assertThat(post("/internal/resumes/senior-angular/document", document(changed))
                        .body())
                .isEqualTo("{\"result\":\"unchanged\"}");
        assertThat(post("/internal/resumes/senior-angular@7/document", document(changed))
                        .body())
                .isEqualTo("{\"result\":\"unknown-revision\"}");
        assertThat(post("/internal/resumes/missing/document", document(changed)).body())
                .isEqualTo("{\"result\":\"not-found\"}");
    }

    @Test
    void tellsTheSenderWhatIsWrongWithARefusedDocument() throws Exception {
        HttpResponse<String> refused = post("/internal/resumes", newResume("senior-angular", "<p>not a CV</p>"));

        assertThat(refused.body()).startsWith("{\"result\":\"invalid-document\",\"problems\":[\"The document must");
        assertThat(post("/internal/resumes", newResume("Senior_Angular", exampleDocument))
                        .body())
                .isEqualTo("{\"result\":\"invalid-slug\"}");
        assertThat(jdbc.queryForObject("select count(*) from resumes", int.class))
                .isZero();
    }

    @Test
    void refusesARequestThatNamesNoOwner() throws Exception {
        HttpResponse<String> refused = post("/internal/resumes", "{\"slug\":\"senior-angular\",\"html\":\"<p>x</p>\"}");

        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).isEqualTo("{\"result\":\"invalid-request\"}");
    }

    private String newResume(String slug, String html) {
        return "{\"ownerId\":\"" + alex + "\",\"slug\":\"" + slug + "\",\"html\":" + asJsonString(html) + "}";
    }

    private String document(String html) {
        return "{\"ownerId\":\"" + alex + "\",\"html\":" + asJsonString(html) + "}";
    }

    private static String asJsonString(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }
}
