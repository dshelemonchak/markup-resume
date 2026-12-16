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

    private static String content(String template, String name) {
        return "{\"title\":\"CV\",\"template\":\"" + template + "\",\"person\":{\"name\":\"" + name
                + "\",\"headline\":null,\"contacts\":[]},\"sections\":[]}";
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
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));

        HttpResponse<String> response = get("/api/v1/resumes");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
                .isEqualTo("[{\"slug\":\"senior-angular\",\"title\":\"Senior Angular\",\"revision\":1,"
                        + "\"updatedAt\":\"2026-11-02T10:00:00.123Z\",\"pinned\":false,\"tags\":[]}]");
    }

    @Test
    void listsTheTagsOfACvInEnumOrder() throws Exception {
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));
        jdbc.update("insert into resume_tags (resume_id, tag) select id, 'fullstack' from resumes");
        jdbc.update("insert into resume_tags (resume_id, tag) select id, 'angular' from resumes");

        assertThat(get("/api/v1/resumes").body()).contains("\"tags\":[\"angular\",\"fullstack\"]");
    }

    @Test
    void servesADocumentAsSandboxedUncachedHtml() throws Exception {
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));

        HttpResponse<String> response = get("/api/v1/resumes/senior-angular/document");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("text/html;charset=UTF-8");
        assertThat(response.headers().firstValue("Content-Security-Policy"))
                .hasValue(ResumeControllerTest.DOCUMENT_POLICY);
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(response.body()).contains("<h1 class=\"resume-name\">Alex</h1>");
        assertThat(response.body()).contains("<style id=\"resume-lib\" data-resume-lib=\"classic@1.0.0\">");
    }

    @Test
    void rendersTheAtsVersionFromTheSameStoredContent() throws Exception {
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));

        HttpResponse<String> ats = get("/api/v1/resumes/senior-angular/document?mode=ats");

        assertThat(ats.statusCode()).isEqualTo(200);
        assertThat(ats.body()).contains("<style id=\"resume-lib\" data-resume-lib=\"classic@1.0.0\">");
        assertThat(ats.body()).contains("<h1 class=\"resume-name\">Alex</h1>");
        assertThat(ats.body())
                .isNotEqualTo(get("/api/v1/resumes/senior-angular/document").body());
    }

    @Test
    void servesTheRevisionTheSlugNames() throws Exception {
        UUID resumeId = createResume("senior-angular", "Senior Angular", content("classic", "Alex"));
        UUID revisionId = UUID.randomUUID();
        insertRevision(revisionId, resumeId, 2, content("classic", "Sam"));
        jdbc.update("update resumes set current_revision_id = ? where id = ?", revisionId, resumeId);

        assertThat(get("/api/v1/resumes/senior-angular@1/document").body())
                .contains("<h1 class=\"resume-name\">Alex</h1>");
        assertThat(get("/api/v1/resumes/senior-angular/document").body())
                .contains("<h1 class=\"resume-name\">Sam</h1>");
    }

    @Test
    void refusesTheAtsVersionOfAContentWhoseTemplateIsUnknown() throws Exception {
        createResume("senior-angular", "Senior Angular", content("modern", "Alex"));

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
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));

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
    private UUID createResume(String slug, String title, String json) {
        UUID resumeId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            jdbc.update("""
                    insert into resumes (id, owner_id, slug, title, current_revision_id, updated_at)
                    values (?, ?, ?, ?, ?, ?)
                    """, resumeId, alex, slug, title, revisionId, Timestamp.from(CHANGED_AT));
            insertRevision(revisionId, resumeId, 1, json);
        });
        return resumeId;
    }

    private void insertRevision(UUID revisionId, UUID resumeId, int number, String json) {
        jdbc.update("""
                insert into resume_revisions (id, resume_id, number, author, kind, content, content_bytes,
                    template_name, template_version)
                values (?, ?, ?, 'system', 'write', ?::jsonb, octet_length(?), 'classic', '1.0.0')
                """, revisionId, resumeId, number, json, json);
    }
}
