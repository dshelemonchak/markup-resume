package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

import io.github.dshelemonchak.markupresume.session.SessionAuthenticationFilter;
import io.github.dshelemonchak.markupresume.session.SessionTokens;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** What GET /api/v1/resumes and GET /api/v1/resumes/{address}/document and /content answer, next to the Node routes. */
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

    @MockitoSpyBean
    ResumeDocumentValidator validator;

    @Autowired
    TemplateLibrary templateLibrary;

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
        assertThat(response.body()).contains("<style id=\"resume-lib\" data-resume-lib=\"classic@1.2.0\">");
    }

    @Test
    void rendersTheAtsVersionFromTheSameStoredContent() throws Exception {
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));

        HttpResponse<String> ats = get("/api/v1/resumes/senior-angular/document?mode=ats");

        assertThat(ats.statusCode()).isEqualTo(200);
        assertThat(ats.body()).contains("<style id=\"resume-lib\" data-resume-lib=\"classic@1.2.0\">");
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
        createResume("senior-angular", "Senior Angular", content("unknown", "Alex"));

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
    void servesTheContentAsAnObjectWithItsRevisionAndAuthor() throws Exception {
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));

        HttpResponse<String> response = get("/api/v1/resumes/senior-angular/content");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
        assertThat(response.body())
                .isEqualTo("{\"revision\":1,\"author\":\"system\",\"content\":" + content("classic", "Alex") + "}");
    }

    @Test
    void servesTheContentOfTheRevisionTheSlugNames() throws Exception {
        UUID resumeId = createResume("senior-angular", "Senior Angular", content("classic", "Alex"));
        UUID revisionId = UUID.randomUUID();
        insertRevision(revisionId, resumeId, 2, content("classic", "Sam"));
        jdbc.update("update resume_revisions set author = 'user' where id = ?", revisionId);
        jdbc.update("update resumes set current_revision_id = ? where id = ?", revisionId, resumeId);

        assertThat(get("/api/v1/resumes/senior-angular@1/content").body())
                .startsWith("{\"revision\":1,\"author\":\"system\"")
                .contains("\"name\":\"Alex\"");
        assertThat(get("/api/v1/resumes/senior-angular/content").body())
                .startsWith("{\"revision\":2,\"author\":\"user\"")
                .contains("\"name\":\"Sam\"");
    }

    @Test
    void answers400ForAMalformedSlugAnd404ForAMissingCvOnContent() throws Exception {
        assertThat(get("/api/v1/resumes/Bad_Id/content").statusCode()).isEqualTo(400);
        assertThat(get("/api/v1/resumes/Bad_Id/content").body()).isEqualTo("{\"error\":\"invalid-slug\"}");
        assertThat(get("/api/v1/resumes/missing/content").statusCode()).isEqualTo(404);
        assertThat(get("/api/v1/resumes/missing/content").body()).isEqualTo("{\"error\":\"not-found\"}");
    }

    @Test
    void servesEveryTemplatesExampleAsItServesAStoredDocument() throws Exception {
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));
        HttpResponse<String> stored = get("/api/v1/resumes/senior-angular/document");

        for (String template : templateLibrary.names()) {
            HttpResponse<String> example = get("/api/v1/templates/" + template + "/document");

            assertThat(example.statusCode()).isEqualTo(200);
            assertThat(example.body()).contains("Alex Morgan");
            for (String header : List.of("Content-Type", "Content-Security-Policy", "Cache-Control")) {
                assertThat(example.headers().firstValue(header))
                        .isPresent()
                        .isEqualTo(stored.headers().firstValue(header));
            }
        }
    }

    @Test
    void answers404ForTheExampleOfAnythingButATemplateName() throws Exception {
        assertAnswer(get("/api/v1/templates/unknown/document"), 404, "{\"error\":\"not-found\"}");
        assertAnswer(get("/api/v1/templates/classic@1.0.0/document"), 404, "{\"error\":\"not-found\"}");
    }

    @Test
    void answers401ForATemplateExampleWhenSignedOut() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/v1/templates/classic/document"))
                .build();

        assertThat(HttpClient.newHttpClient()
                        .send(request, HttpResponse.BodyHandlers.ofString())
                        .statusCode())
                .isEqualTo(401);
    }

    @Test
    void answers404ForAnotherUsersContent() throws Exception {
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));
        UUID sam = jdbc.queryForObject("insert into users (name) values ('Sam') returning id", UUID.class);
        jdbc.update("update resumes set owner_id = ?", sam);

        assertThat(get("/api/v1/resumes/senior-angular/content").statusCode()).isEqualTo(404);
        assertThat(get("/api/v1/resumes/senior-angular@1/content").statusCode()).isEqualTo(404);
    }

    @Test
    void answers401ForContentWhenSignedOut() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/v1/resumes/senior-angular/content"))
                .build();

        assertThat(HttpClient.newHttpClient()
                        .send(request, HttpResponse.BodyHandlers.ofString())
                        .statusCode())
                .isEqualTo(401);
    }

    @Test
    void savesAnEditAndAnswersTheSameContentAsUnchanged() throws Exception {
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));

        HttpResponse<String> saved = save("senior-angular?1:1", content("classic", "Zo\u00eb"));

        assertThat(saved.statusCode()).isEqualTo(200);
        assertThat(saved.body()).isEqualTo("{\"revision\":2,\"saved\":true}");
        assertThat(get("/api/v1/resumes/senior-angular/content").body())
                .startsWith("{\"revision\":2,\"author\":\"user\"")
                .contains("Zo\u00eb");
        HttpResponse<String> again = save("senior-angular?1:1", content("classic", "Zo\u00eb"));
        assertThat(again.statusCode()).isEqualTo(200);
        assertThat(again.body()).isEqualTo("{\"revision\":2,\"saved\":false}");
    }

    @Test
    void refusesAnEditOverARevisionTheUserHasNotSeen() throws Exception {
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));
        save("senior-angular?1:1", content("classic", "Sam"));

        assertAnswer(
                save("senior-angular?1:1", content("classic", "Kim")),
                409,
                "{\"error\":\"revision-conflict\",\"revision\":2,\"author\":\"user\"}");
    }

    @Test
    void refusesAnEditOfAnAddressThatCannotBeSaved() throws Exception {
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));
        String edit = content("classic", "Sam");

        assertAnswer(save("Bad_Id?1:1", edit), 400, "{\"error\":\"invalid-slug\"}");
        assertAnswer(save("senior-angular@1?1:1", edit), 400, "{\"error\":\"invalid-slug\"}");
        assertAnswer(save("missing?1:1", edit), 404, "{\"error\":\"not-found\"}");
        for (String basedOn : List.of("-1", "0", "7")) {
            assertAnswer(save("senior-angular?" + basedOn + ":1", edit), 404, "{\"error\":\"unknown-revision\"}");
        }

        UUID sam = jdbc.queryForObject("insert into users (name) values ('Sam') returning id", UUID.class);
        jdbc.update("update resumes set owner_id = ?", sam);
        assertAnswer(save("senior-angular?1:1", edit), 404, "{\"error\":\"not-found\"}");
    }

    @Test
    void refusesAMalformedSaveRequest() throws Exception {
        String path = "/api/v1/resumes/senior-angular/revisions";
        String invalid = "{\"error\":\"invalid-request\"}";

        assertAnswer(send(path + "?basedOn=1&seen=1", "application/json", ""), 400, invalid);
        assertAnswer(send(path + "?basedOn=1", "application/json", "{}"), 400, invalid);
        assertAnswer(send(path + "?seen=1", "application/json", "{}"), 400, invalid);
        assertAnswer(send(path + "?basedOn=one&seen=1", "application/json", "{}"), 400, invalid);
        assertAnswer(send(path + "?basedOn=1&seen=1.5", "application/json", "{}"), 400, invalid);
        assertAnswer(send(path + "?basedOn=1&seen=1", "text/plain", "{}"), 415, invalid);
    }

    @Test
    void refusesContentThatIsTooLargeOrInvalid() throws Exception {
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));

        assertAnswer(
                save("senior-angular?1:1", "x".repeat(300_000)),
                413,
                "{\"error\":\"too-large\",\"bytes\":300000,\"limitBytes\":262144}");
        assertAnswer(
                save("senior-angular?1:1", content("classic", " ")),
                422,
                "{\"error\":\"invalid-content\",\"problems\":[{\"path\":\"person.name\",\"code\":\"required\","
                        + "\"message\":\"person.name must not be blank.\"}]}");
        assertThat(save("senior-angular?1:1", "null").body())
                .isEqualTo("{\"error\":\"invalid-content\",\"problems\":[{\"path\":null,\"code\":\"malformed\","
                        + "\"message\":\"The content must be a JSON object, not null.\"}]}");
    }

    @Test
    void refusesAnEditPastTheRevisionLimit() throws Exception {
        UUID resumeId = createResume("senior-angular", "Senior Angular", content("classic", "Alex"));
        jdbc.update("""
                insert into resume_revisions
                    (resume_id, number, author, kind, content, content_bytes, template_name, template_version)
                select ?, n, 'claude', 'write', '{}', 2, 'classic', '1.0.0' from generate_series(2, 100) n
                """, resumeId);

        assertAnswer(
                save("senior-angular?1:1", content("classic", "Sam")),
                409,
                "{\"error\":\"too-many-revisions\",\"limit\":100}");
    }

    @Test
    void refusesAnEditThatDoesNotFitTheStorage() throws Exception {
        String first = content("classic", "Alex");
        UUID resumeId = createResume("senior-angular", "Senior Angular", first);
        jdbc.update("""
                insert into resume_revisions
                    (resume_id, number, author, kind, content, content_bytes, template_name, template_version)
                select ?, n, 'claude', 'write', '{}', 2097152, 'classic', '1.0.0' from generate_series(2, 26) n
                """, resumeId);

        assertAnswer(
                save("senior-angular?1:1", content("classic", "Sam")),
                409,
                "{\"error\":\"storage-full\",\"usedBytes\":" + (25 * 2097152 + first.length())
                        + ",\"limitBytes\":52428800}");
    }

    @Test
    void refusesAnEditWithANulCharacter() throws Exception {
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));

        assertAnswer(
                save("senior-angular?1:1", content("classic", "Sam\\u0000")),
                422,
                "{\"error\":\"invalid-content\",\"problems\":[{\"path\":\"person.name\",\"code\":\"malformed\","
                        + "\"message\":\"person.name: the NUL character (U+0000) is not allowed.\"}]}");
        assertThat(jdbc.queryForObject("select count(*) from resume_revisions", int.class))
                .isOne();
    }

    @Test
    void asksToRetryLaterAfterThirtySaves() throws Exception {
        for (int i = 0; i < 30; i++) {
            save("missing?1:1", content("classic", "Sam"));
        }

        HttpResponse<String> response = save("missing?1:1", content("classic", "Sam"));

        assertAnswer(response, 429, "{\"error\":\"rate-limited\"}");
        assertThat(Long.parseLong(response.headers().firstValue("Retry-After").orElseThrow()))
                .isBetween(1L, 600L);
    }

    @Test
    void asksToRetryLaterWhileBothValidationTurnsAreTaken() throws Exception {
        CountDownLatch validating = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(call -> {
                    validating.countDown();
                    assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
                    return call.callRealMethod();
                })
                .when(validator)
                .validate(anyString());
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            try {
                executor.submit(() -> save("missing?1:1", "{}"));
                executor.submit(() -> save("missing?1:1", "{}"));
                assertThat(validating.await(5, TimeUnit.SECONDS)).isTrue();

                HttpResponse<String> response = save("missing?1:1", "{}");

                assertAnswer(response, 503, "{\"error\":\"busy\"}");
                assertThat(response.headers().firstValue("Retry-After")).hasValue("5");
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void savesNothingWithoutASessionOrTheAppsOrigin() throws Exception {
        assertPostNeedsASessionAndTheAppsOrigin("/api/v1/resumes/senior-angular/revisions?basedOn=1&seen=1");
    }

    @Test
    void rendersADraftAsTheDocumentRouteRendersItStored() throws Exception {
        String content = content("classic", "Alex");
        createResume("senior-angular", "Senior Angular", content);

        for (String query : List.of("", "?mode=ats")) {
            HttpResponse<String> draft = send("/api/v1/resumes/render" + query, "application/json", content);
            HttpResponse<String> stored = get("/api/v1/resumes/senior-angular/document" + query);

            assertAnswer(draft, 200, stored.body());
            for (String header : List.of("Content-Type", "Content-Security-Policy", "Cache-Control")) {
                assertThat(draft.headers().firstValue(header))
                        .isPresent()
                        .isEqualTo(stored.headers().firstValue(header));
            }
        }
    }

    @Test
    void rendersAHalfFilledFormAndStoresNothing() throws Exception {
        String draft = "{\"template\":\"classic\",\"person\":{\"contacts\":[]},\"sections\":[{\"type\":\"experience\","
                + "\"items\":[{\"name\":\"\",\"projects\":[]}]}]}";

        HttpResponse<String> response = send("/api/v1/resumes/render", "application/json", draft);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("class=\"resume-employer-name\"");
        assertThat(jdbc.queryForObject("select count(*) from resumes", int.class))
                .isZero();
        assertThat(jdbc.queryForObject("select count(*) from resume_revisions", int.class))
                .isZero();
    }

    @Test
    void refusesADraftItCannotRender() throws Exception {
        String path = "/api/v1/resumes/render";

        assertAnswer(
                send(path, "application/json", content("unknown", "Alex")),
                422,
                "{\"error\":\"invalid-content\",\"problems\":[{\"path\":\"template\",\"code\":\"unknown-template\","
                        + "\"message\":\"Unknown template \\\"unknown\\\"; use one of: classic, formal, modern.\"}]}");
        assertAnswer(
                send(path, "application/json", "x".repeat(300_000)),
                413,
                "{\"error\":\"too-large\",\"bytes\":300000,\"limitBytes\":262144}");
        assertAnswer(send(path, "application/json", ""), 400, "{\"error\":\"invalid-request\"}");
        assertAnswer(send(path, "text/plain", "{}"), 415, "{\"error\":\"invalid-request\"}");
    }

    @Test
    void rendersNothingWithoutASessionOrTheAppsOrigin() throws Exception {
        assertPostNeedsASessionAndTheAppsOrigin("/api/v1/resumes/render");
    }

    @Test
    void limitsRendersApartFromSaves() throws Exception {
        createResume("senior-angular", "Senior Angular", content("classic", "Alex"));
        for (int i = 0; i < 120; i++) {
            send("/api/v1/resumes/render", "application/json", content("classic", "Alex"));
        }

        HttpResponse<String> limited = send("/api/v1/resumes/render", "application/json", content("classic", "Alex"));

        assertAnswer(limited, 429, "{\"error\":\"rate-limited\"}");
        assertThat(Long.parseLong(limited.headers().firstValue("Retry-After").orElseThrow()))
                .isBetween(1L, 60L);
        for (int i = 1; i <= 30; i++) {
            assertThat(save("senior-angular?1:" + i, content("classic", "Sam " + i))
                            .statusCode())
                    .isEqualTo(200);
        }
    }

    @Test
    void treatsACvWhoseSlugIsRenderLikeAnyOther() throws Exception {
        createResume("render", "Render", content("classic", "Alex"));

        assertThat(get("/api/v1/resumes/render/content").statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/resumes/render/document").statusCode()).isEqualTo(200);
        assertThat(post("/api/v1/resumes/render/pin").body()).isEqualTo("{\"pinned\":true}");
        assertThat(save("render?1:1", content("classic", "Sam")).statusCode()).isEqualTo(200);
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

    private HttpResponse<String> save(String target, String content) throws Exception {
        String[] parts = target.split("[?:]");
        return send(
                "/api/v1/resumes/" + parts[0] + "/revisions?basedOn=" + parts[1] + "&seen=" + parts[2],
                "application/json",
                content);
    }

    private void assertPostNeedsASessionAndTheAppsOrigin(String path) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}"));
        HttpRequest signedOut =
                request.copy().header("Origin", "http://localhost:4200").build();
        HttpRequest noOrigin = request.copy()
                .header("Cookie", SessionAuthenticationFilter.SESSION_COOKIE + "=" + TOKEN)
                .build();

        assertThat(HttpClient.newHttpClient()
                        .send(signedOut, HttpResponse.BodyHandlers.ofString())
                        .statusCode())
                .isEqualTo(401);
        assertThat(HttpClient.newHttpClient()
                        .send(noOrigin, HttpResponse.BodyHandlers.ofString())
                        .statusCode())
                .isEqualTo(403);
    }

    private HttpResponse<String> send(String path, String contentType, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Cookie", SessionAuthenticationFilter.SESSION_COOKIE + "=" + TOKEN)
                .header("Origin", "http://localhost:4200")
                .header("Content-Type", contentType)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static void assertAnswer(HttpResponse<String> response, int status, String body) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.body()).isEqualTo(body);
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
