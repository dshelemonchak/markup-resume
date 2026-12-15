package io.github.dshelemonchak.markupresume.resume;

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

/** What GET /api/v1/resumes and GET /api/v1/resumes/{address}/document answer, next to the Node routes. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class ResumeRoutesIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final String TOKEN = "A".repeat(43);
    private static final Instant CHANGED_AT = Instant.parse("2026-11-02T10:00:00.123Z");

    private static String document(String template) {
        return "<!doctype html>\n<html>\n  <head>\n    <meta name=\"resume:template\" content=\"" + template
                + "\" />\n  </head>\n  <body>CV</body>\n</html>\n";
    }

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    private UUID alex;

    @BeforeEach
    void signInAUser() {
        jdbc.update("delete from resumes");
        jdbc.update("delete from users");
        alex = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
        jdbc.update(
                "insert into sessions (user_id, token_hash, last_seen_at, expires_at) values (?, ?, ?, ?)",
                alex,
                SessionTokens.hash(TOKEN).orElseThrow(),
                Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now().plus(Duration.ofDays(30))));
    }

    @Test
    void listsTheUsersCvs() throws Exception {
        createResume("senior-angular", "Senior Angular", document("classic@0.0.4"));

        HttpResponse<String> response = get("/api/v1/resumes");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .isEqualTo("[{\"slug\":\"senior-angular\",\"title\":\"Senior Angular\",\"revision\":1,"
                        + "\"updatedAt\":\"2026-11-02T10:00:00.123Z\",\"pinned\":false,\"tags\":[]}]");
    }

    @Test
    void listsTheTagsOfACvInEnumOrder() throws Exception {
        createResume("senior-angular", "Senior Angular", document("classic@0.0.4"));
        jdbc.update("insert into resume_tags (resume_id, tag) select id, 'fullstack' from resumes");
        jdbc.update("insert into resume_tags (resume_id, tag) select id, 'angular' from resumes");

        assertThat(get("/api/v1/resumes").body()).contains("\"tags\":[\"angular\",\"fullstack\"]");
    }

    @Test
    void servesADocumentAsSandboxedUncachedHtml() throws Exception {
        createResume("senior-angular", "Senior Angular", document("classic@0.0.4"));

        HttpResponse<String> response = get("/api/v1/resumes/senior-angular/document");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("text/html;charset=UTF-8");
        assertThat(response.headers().firstValue("Content-Security-Policy"))
                .hasValue(ResumeControllerTest.DOCUMENT_POLICY);
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(response.body()).isEqualTo(document("classic@0.0.4"));
    }

    @Test
    void servesTheSameDocumentRestyledAsAtsWithoutChangingWhatIsStored() throws Exception {
        createResume("senior-angular", "Senior Angular", document("classic@0.0.4"));

        HttpResponse<String> ats = get("/api/v1/resumes/senior-angular/document?mode=ats");

        assertThat(ats.statusCode()).isEqualTo(200);
        assertThat(ats.body()).contains("<style id=\"resume-lib\" data-resume-lib=\"classic@0.0.4\">");
        assertThat(ats.body()).contains("<body>CV</body>");
        assertThat(get("/api/v1/resumes/senior-angular/document").body()).isEqualTo(document("classic@0.0.4"));
    }

    @Test
    void servesTheRevisionTheSlugNames() throws Exception {
        UUID resumeId = createResume("senior-angular", "Senior Angular", document("classic@0.0.4"));
        UUID revisionId = UUID.randomUUID();
        insertRevision(revisionId, resumeId, 2, "<html>second</html>");
        jdbc.update("update resumes set current_revision_id = ? where id = ?", revisionId, resumeId);

        assertThat(get("/api/v1/resumes/senior-angular@1/document").body()).isEqualTo(document("classic@0.0.4"));
        assertThat(get("/api/v1/resumes/senior-angular/document").body()).isEqualTo("<html>second</html>");
    }

    @Test
    void refusesTheAtsVersionOfADocumentWhoseTemplateIsUnknown() throws Exception {
        createResume("senior-angular", "Senior Angular", document("modern@9.9.9"));

        HttpResponse<String> response = get("/api/v1/resumes/senior-angular/document?mode=ats");

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(response.body()).startsWith("{\"error\":\"no-variant\",\"problem\":\"Unknown template");
    }

    @Test
    void answers400ForAMalformedSlugAnd404ForAMissingCv() throws Exception {
        assertThat(get("/api/v1/resumes/Bad_Id/document").statusCode()).isEqualTo(400);
        assertThat(get("/api/v1/resumes/Bad_Id/document").body()).isEqualTo("{\"error\":\"invalid-slug\"}");
        assertThat(get("/api/v1/resumes/missing/document").statusCode()).isEqualTo(404);
        assertThat(get("/api/v1/resumes/missing/document").body()).isEqualTo("{\"error\":\"not-found\"}");
    }

    @Test
    void pinsAndUnpinsACv() throws Exception {
        createResume("senior-angular", "Senior Angular", document("classic@0.0.4"));

        HttpResponse<String> pinned = post("/api/v1/resumes/senior-angular/pin");

        assertThat(pinned.statusCode()).isEqualTo(200);
        assertThat(pinned.body()).isEqualTo("{\"pinned\":true}");
        assertThat(post("/api/v1/resumes/senior-angular/pin").body()).isEqualTo("{\"pinned\":false}");
        assertThat(get("/api/v1/resumes").body()).contains("\"pinned\":false");
    }

    @Test
    void answers400ForAMalformedSlugAnd404ForAMissingCvOnPinning() throws Exception {
        assertThat(post("/api/v1/resumes/Bad_Id/pin").statusCode()).isEqualTo(400);
        assertThat(post("/api/v1/resumes/Bad_Id/pin").body()).isEqualTo("{\"error\":\"invalid-slug\"}");
        assertThat(post("/api/v1/resumes/missing/pin").statusCode()).isEqualTo(404);
        assertThat(post("/api/v1/resumes/missing/pin").body()).isEqualTo("{\"error\":\"not-found\"}");
    }

    private HttpResponse<String> post(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Cookie", SessionAuthenticationFilter.SESSION_COOKIE + "=" + TOKEN)
                .header("Origin", "http://localhost:4200")
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Cookie", SessionAuthenticationFilter.SESSION_COOKIE + "=" + TOKEN)
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    /** A CV with its first revision, in one transaction: the CV points at a revision that is written after it. */
    private UUID createResume(String slug, String title, String html) {
        UUID resumeId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            jdbc.update("""
                    insert into resumes (id, owner_id, slug, title, current_revision_id, updated_at)
                    values (?, ?, ?, ?, ?, ?)
                    """, resumeId, alex, slug, title, revisionId, Timestamp.from(CHANGED_AT));
            insertRevision(revisionId, resumeId, 1, html);
        });
        return resumeId;
    }

    private void insertRevision(UUID revisionId, UUID resumeId, int number, String html) {
        jdbc.update("""
                insert into resume_revisions (id, resume_id, number, author, kind, html, template_name,
                    template_version)
                values (?, ?, ?, 'system', 'write', ?, 'classic', '0.0.4')
                """, revisionId, resumeId, number, html);
    }
}
