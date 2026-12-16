package io.github.dshelemonchak.markupresume.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import io.github.dshelemonchak.markupresume.session.SessionAuthenticationFilter;
import io.github.dshelemonchak.markupresume.session.SessionTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** What GET /api/v1/resumes/{slug}/pdf answers, next to the Node route; Chromium and poppler are stand-ins. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class PdfRouteIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final String TOKEN = "A".repeat(43);
    private static final byte[] PDF = {37, 80, 68, 70};
    private static final String CONTENT = "{\"title\":\"CV\",\"template\":\"classic\",\"person\":{\"name\":\"Alex\","
            + "\"headline\":null,\"contacts\":[]},\"sections\":[]}";

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    @MockitoBean
    ChromePdfRenderer renderer;

    @MockitoBean
    PopplerPdfInspector inspector;

    private UUID alex;

    @BeforeEach
    void signInAUserWhoseCvsPrintCleanly() throws Exception {
        jdbc.update("delete from resumes");
        jdbc.update("delete from users");
        alex = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
        jdbc.update(
                "insert into sessions (user_id, token_hash, last_seen_at, expires_at) values (?, ?, ?, ?)",
                alex,
                SessionTokens.hash(TOKEN).orElseThrow(),
                Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now().plus(Duration.ofDays(30))));
        given(renderer.isAvailable()).willReturn(true);
        given(renderer.render(anyString()))
                .willReturn(new ChromePdfRenderer.RenderedResume(
                        PDF, new PageSnapshot("Alex – CV", List.of("Hello"), List.of())));
        given(inspector.inspect(any())).willReturn(new PdfFacts(List.of(), "Hello\n", List.of()));
    }

    @Test
    void servesTheCheckedPdfAsAnUncachedDownloadNamedAfterTheTitle() throws Exception {
        createResume("senior-angular", CONTENT);

        HttpResponse<byte[]> response = get("/api/v1/resumes/senior-angular/pdf", true);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/pdf");
        assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(response.headers().firstValue("Content-Disposition"))
                .hasValue("attachment; filename=\"Alex _ CV.pdf\"; filename*=UTF-8''Alex%20%E2%80%93%20CV.pdf");
        assertThat(response.body()).isEqualTo(PDF);
    }

    @Test
    void holdsBackAPdfWithProblemsUnlessForced() throws Exception {
        createResume("senior-angular", CONTENT);
        given(inspector.inspect(any())).willReturn(new PdfFacts(List.of(), "", List.of()));

        HttpResponse<byte[]> held = get("/api/v1/resumes/senior-angular/pdf", true);

        assertThat(held.statusCode()).isEqualTo(422);
        assertThat(new String(held.body()))
                .isEqualTo("{\"error\":\"pdf-check-failed\",\"problems\":["
                        + "{\"code\":\"words-missing\",\"words\":[\"Hello\"]},"
                        + "{\"code\":\"block-split\",\"block\":\"Hello\"}]}");
        HttpResponse<byte[]> forced = get("/api/v1/resumes/senior-angular/pdf?force=1", true);
        assertThat(forced.statusCode()).isEqualTo(200);
        assertThat(forced.body()).isEqualTo(PDF);
    }

    @Test
    void refusesTheAtsVersionOfACvWhoseTemplateIsUnknown() throws Exception {
        createResume("senior-angular", CONTENT.replace("\"classic\"", "\"modern\""));

        HttpResponse<byte[]> response = get("/api/v1/resumes/senior-angular/pdf?mode=ats", true);

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(new String(response.body())).startsWith("{\"error\":\"no-variant\",\"problem\":\"Unknown template");
    }

    @Test
    void answers400ForAMalformedSlugOrARevisionAnd404ForAMissingCv() throws Exception {
        createResume("senior-angular", CONTENT);

        assertThat(get("/api/v1/resumes/Bad_Id/pdf", true).statusCode()).isEqualTo(400);
        HttpResponse<byte[]> revision = get("/api/v1/resumes/senior-angular@1/pdf", true);
        assertThat(revision.statusCode()).isEqualTo(400);
        assertThat(new String(revision.body())).isEqualTo("{\"error\":\"invalid-slug\"}");
        HttpResponse<byte[]> missing = get("/api/v1/resumes/missing/pdf", true);
        assertThat(missing.statusCode()).isEqualTo(404);
        assertThat(new String(missing.body())).isEqualTo("{\"error\":\"not-found\"}");
    }

    @Test
    void answers501WithoutAChromium() throws Exception {
        given(renderer.isAvailable()).willReturn(false);

        HttpResponse<byte[]> response = get("/api/v1/resumes/senior-angular/pdf", true);

        assertThat(response.statusCode()).isEqualTo(501);
        assertThat(new String(response.body())).isEqualTo("{\"error\":\"pdf-unavailable\"}");
    }

    @Test
    void answers401WithoutASession() throws Exception {
        createResume("senior-angular", CONTENT);

        assertThat(get("/api/v1/resumes/senior-angular/pdf", false).statusCode())
                .isEqualTo(401);
    }

    private HttpResponse<byte[]> get(String path, boolean signedIn) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (signedIn) {
            request.header("Cookie", SessionAuthenticationFilter.SESSION_COOKIE + "=" + TOKEN);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    /** A CV with its first revision, in one transaction: the CV points at a revision that is written after it. */
    private void createResume(String slug, String json) {
        UUID resumeId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            jdbc.update("""
                    insert into resumes (id, owner_id, slug, title, current_revision_id, updated_at)
                    values (?, ?, ?, 'Senior Angular', ?, ?)
                    """, resumeId, alex, slug, revisionId, Timestamp.from(Instant.now()));
            jdbc.update("""
                    insert into resume_revisions (id, resume_id, number, author, kind, content, content_bytes,
                        template_name, template_version)
                    values (?, ?, 1, 'system', 'write', ?::jsonb, octet_length(?), 'classic', '1.0.0')
                    """, revisionId, resumeId, json, json);
        });
    }
}
