package io.github.dshelemonchak.markupresume.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.claude.ClaudeActivityFilter;
import io.github.dshelemonchak.markupresume.resume.ResumeService;
import io.github.dshelemonchak.markupresume.resume.RevisionAuthor;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContentMapper;
import io.github.dshelemonchak.markupresume.session.SessionAuthenticationFilter;
import io.github.dshelemonchak.markupresume.session.SessionTokens;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The MCP tools as Claude calls them in a local run: JSON-RPC over POST /mcp, for the owner of OWNER_GITHUB_ID. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "markup.owner-github-id=1234")
@Testcontainers
class ResumeMcpToolsIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ResumeService resumeService;

    @Autowired
    TemplateLibrary templateLibrary;

    private UUID owner;

    @BeforeEach
    void anOwnerSignedInWithGitHub() {
        jdbc.update("delete from resumes");
        jdbc.update("delete from users");
        owner = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
        jdbc.update(
                "insert into user_identities (user_id, provider, provider_user_id) values (?, 'github', '1234')",
                owner);
    }

    @Test
    void listsTheOwnersCvsAsJsonText() throws Exception {
        String example = Files.readString(Path.of("../packages/styles/templates/classic/example.json"));
        resumeService.createDocument(owner, "senior-angular", example, RevisionAuthor.CLAUDE);

        JsonNode result = callTool("list_resumes", "{}");

        assertThat(result.path("isError").asBoolean()).isFalse();
        JsonNode cv = JSON.readTree(result.path("content").get(0).path("text").asString())
                .path("resumes")
                .get(0);
        assertThat(cv.path("slug").asString()).isEqualTo("senior-angular");
        assertThat(cv.path("revision").asInt()).isEqualTo(1);
        assertThat(cv.path("address").asString()).isEqualTo("senior-angular@1");
        assertThat(cv.path("updatedAt").asString()).matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\.\\d{3}Z");
    }

    @Test
    void readsTheCurrentRevisionAndSaysWhichItIs() throws Exception {
        String example = Files.readString(Path.of("../packages/styles/templates/classic/example.json"));
        resumeService.createDocument(owner, "senior-angular", example, RevisionAuthor.CLAUDE);

        JsonNode result = callTool("read_resume", "{\"resume\":\"senior-angular\"}");

        assertThat(result.path("isError").asBoolean()).isFalse();
        assertThat(result.path("content").get(0).path("text").asString())
                .isEqualTo("This is senior-angular@1, the current revision.");
        assertThat(result.path("content").get(1).path("text").asString()).isEqualTo(canonicalContent(1));
    }

    @Test
    void namesTheCurrentRevisionWhenReadingAnEarlierOne() throws Exception {
        String example = Files.readString(Path.of("../packages/styles/templates/classic/example.json"));
        resumeService.createDocument(owner, "senior-angular", example, RevisionAuthor.CLAUDE);
        resumeService.saveDocument(
                owner, "senior-angular", example.replace("Alex Morgan", "Alexandra Morgan"), RevisionAuthor.CLAUDE);

        JsonNode result = callTool("read_resume", "{\"resume\":\"senior-angular@1\"}");

        assertThat(result.path("content").get(0).path("text").asString())
                .isEqualTo("This is senior-angular@1, an earlier revision; the current one is senior-angular@2.");
        assertThat(result.path("content").get(1).path("text").asString()).isEqualTo(canonicalContent(1));
    }

    @Test
    void tellsClaudeToUseASlugFromTheListForAnAddressItCannotRead() throws Exception {
        JsonNode missing = callTool("read_resume", "{\"resume\":\"missing\"}");
        JsonNode invalid = callTool("read_resume", "{\"resume\":\"Senior Angular\"}");

        assertThat(missing.path("isError").asBoolean()).isTrue();
        assertThat(missing.path("content").get(0).path("text").asString())
                .isEqualTo("There is no CV \"missing\". Use a slug from list_resumes.");
        assertThat(invalid.path("isError").asBoolean()).isTrue();
        assertThat(invalid.path("content").get(0).path("text").asString())
                .isEqualTo("\"Senior Angular\" is not a valid slug or address: lower-case words joined by single"
                        + " hyphens, optionally @number. Use a slug from list_resumes.");
    }

    @Test
    void createsACvAsClaudeAndRefusesTheSameSlugAgain() throws Exception {
        String arguments = arguments("senior-angular", example());

        assertThat(text(callTool("create_resume", arguments)))
                .isEqualTo("Created CV \"senior-angular\". The user sees it in the Markup Résumé viewer.");
        JsonNode again = callTool("create_resume", arguments);
        assertThat(again.path("isError").asBoolean()).isTrue();
        assertThat(text(again))
                .isEqualTo("A CV \"senior-angular\" already exists; nothing was written. Choose a slug that is not in"
                        + " list_resumes, or use write_resume if you meant to change that CV.");
        assertThat(jdbc.queryForObject("select author::text from resume_revisions", String.class))
                .isEqualTo("claude");
    }

    @Test
    void refusesToCreateACvUnderAnInvalidSlug() throws Exception {
        JsonNode result = callTool("create_resume", arguments("Senior Angular", example()));

        assertThat(result.path("isError").asBoolean()).isTrue();
        assertThat(text(result))
                .isEqualTo("\"Senior Angular\" is not a valid slug: use lower-case words joined by single hyphens.");
    }

    @Test
    void writesTheNextRevisionAndThenNothingForTheSameDocument() throws Exception {
        resumeService.createDocument(owner, "senior-angular", example(), RevisionAuthor.CLAUDE);
        String changed = arguments("senior-angular", example().replace("Alex Morgan", "Alexandra Morgan"));

        assertThat(text(callTool("write_resume", changed)))
                .isEqualTo("Saved as senior-angular@2; earlier revisions are kept.");
        assertThat(text(callTool("write_resume", changed)))
                .isEqualTo("CV \"senior-angular\" already has exactly this content; nothing was written.");
    }

    @Test
    void warnsWhenAWriteLeavesNewerRevisionsOut() throws Exception {
        resumeService.createDocument(owner, "senior-angular", example(), RevisionAuthor.CLAUDE);
        resumeService.saveDocument(owner, "senior-angular", example().replace("Alex", "Alexa"), RevisionAuthor.CLAUDE);
        resumeService.saveDocument(owner, "senior-angular", example().replace("Alex", "Alexis"), RevisionAuthor.CLAUDE);

        assertThat(text(callTool("write_resume", arguments("senior-angular@1", example()))))
                .isEqualTo("Saved as senior-angular@4; earlier revisions are kept. Warning: it is based on"
                        + " senior-angular@1, so @2 to @3 are not in it. Tell the user, who decides what to do.");
    }

    @Test
    void tellsClaudeWhatIsWrongWithAWriteItCannotMake() throws Exception {
        resumeService.createDocument(owner, "senior-angular", example(), RevisionAuthor.CLAUDE);

        assertThat(text(callTool("write_resume", arguments("missing", example()))))
                .isEqualTo("There is no CV \"missing\". Use a slug from list_resumes.");
        assertThat(text(callTool("write_resume", arguments("senior-angular@7", example()))))
                .isEqualTo("CV \"senior-angular@7\" has no such revision. Read it by its slug to see the current"
                        + " revision.");
        assertThat(text(callTool("write_resume", arguments("senior-angular", "<p>no document</p>"))))
                .startsWith("The content was not saved:\n- ");
        assertThat(text(callTool("write_resume", arguments("senior-angular", "x".repeat(256 * 1024 + 1)))))
                .isEqualTo("The content is 257 KiB; the limit is 256 KiB. Nothing was saved.");
    }

    @Test
    void namesEachProblemOfTheContentItDoesNotSave() throws Exception {
        resumeService.createDocument(owner, "senior-angular", example(), RevisionAuthor.CLAUDE);
        String blankName = example().replace("\"Alex Morgan\"", "\" \"");
        String badLink = example().replace("https://www.linkedin.com/in/example", "javascript:alert(1)");

        assertThat(text(callTool("write_resume", arguments("senior-angular", blankName))))
                .isEqualTo("The content was not saved:\n- person.name must not be blank.");
        assertThat(text(callTool("write_resume", arguments("senior-angular", badLink))))
                .isEqualTo("The content was not saved:\n- person.contacts[1].href: a linkedin link must start with"
                        + " https:// or http://.");
    }

    @Test
    void refusesAnOversizedBodyWith413WhetherItsLengthIsDeclaredOrChunked() throws Exception {
        byte[] oversized = ("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":\""
                        + "x".repeat(ClaudeActivityFilter.MAX_BODY_BYTES)
                        + "\"}")
                .getBytes(StandardCharsets.UTF_8);

        for (HttpRequest.BodyPublisher body : List.of(
                HttpRequest.BodyPublishers.ofByteArray(oversized),
                HttpRequest.BodyPublishers.fromPublisher(HttpRequest.BodyPublishers.ofByteArray(oversized)))) {
            HttpResponse<String> response = HttpClient.newHttpClient()
                    .send(
                            HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/mcp"))
                                    .header("Content-Type", "application/json")
                                    .header("Accept", "application/json, text/event-stream")
                                    .POST(body)
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).isEqualTo(413);
            assertThat(response.body()).isEqualTo("{\"error\":\"payload-too-large\"}");
        }
    }

    @Test
    void namesTheTemplatesOfTheStyleLibraryInTheHandshake() throws Exception {
        JsonNode result = call(
                "initialize",
                "{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},\"clientInfo\":{\"name\":\"test\",\"version\":\"0\"}}");

        assertThat(result.path("instructions").asString())
                .contains("; templates: " + String.join(", ", templateLibrary.names()) + ".\n");
    }

    @Test
    void showsTheClientAndItsLastToolCallInTheSidebarStatus() throws Exception {
        call(
                "initialize",
                "{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},\"clientInfo\":{\"name\":\"claude-code\",\"version\":\"2.1.0\"}}");
        callTool("list_resumes", "{}");
        String token = "A".repeat(43);
        jdbc.update(
                "insert into sessions (user_id, token_hash, last_seen_at, expires_at) values (?, ?, now(), now() + interval '1 day')",
                owner,
                SessionTokens.hash(token).orElseThrow());

        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(
                        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/claude/sessions"))
                                .header("Cookie", SessionAuthenticationFilter.SESSION_COOKIE + "=" + token)
                                .build(),
                        HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode session = JSON.readTree(response.body()).get(0);
        assertThat(session.path("id").asString()).isEqualTo("local");
        assertThat(session.path("client").asString()).isEqualTo("claude-code");
        assertThat(session.path("version").asString()).isEqualTo("2.1.0");
        assertThat(session.path("lastActivityAt").asString()).isNotBlank();
    }

    @Test
    void readsATemplateByItsName() throws Exception {
        JsonNode result = callTool("read_template", "{\"template\":\"classic\"}");

        assertThat(result.path("isError").asBoolean()).isFalse();
        assertThat(result.path("content").get(0).path("text").asString())
                .startsWith("# Template \"classic\"")
                .contains("```json\n{\n  \"title\"");
    }

    @Test
    void readsTheUsersDefaultTemplateWhenNoneIsNamed() throws Exception {
        jdbc.update("update users set default_template = 'modern' where id = ?", owner);

        assertThat(text(callTool("read_template", "{}"))).startsWith("# Template \"modern\"");
        assertThat(text(callTool("read_template", "{\"template\":\"\"}"))).startsWith("# Template \"modern\"");
        assertThat(text(callTool("read_template", "{\"template\":\"classic\"}")))
                .startsWith("# Template \"classic\"");
    }

    @Test
    void tellsClaudeWhichTemplateANewCvTakesInTheHandshake() throws Exception {
        JsonNode result = call(
                "initialize",
                "{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},\"clientInfo\":{\"name\":\"test\",\"version\":\"0\"}}");

        assertThat(result.path("instructions").asString())
                .contains("A new CV based on an existing one keeps that CV's template.")
                .contains("For any other new CV, call read_template without a name");
    }

    @Test
    void namesTheTemplatesWhenAskedForOneThatDoesNotExist() throws Exception {
        JsonNode result = callTool("read_template", "{\"template\":\"unknown\"}");

        assertThat(result.path("isError").asBoolean()).isTrue();
        assertThat(result.path("content").get(0).path("text").asString())
                .isEqualTo("There is no template \"unknown\". Templates: " + String.join(", ", templateLibrary.names())
                        + ".");
    }

    @Test
    void setsTagsOfSeveralCvsAndShowsThemInListAndRead() throws Exception {
        resumeService.createDocument(owner, "senior-angular", example(), RevisionAuthor.CLAUDE);
        resumeService.createDocument(owner, "java-dev", example(), RevisionAuthor.CLAUDE);

        JsonNode result = callTool(
                "set_resume_tags",
                "{\"resumes\":[{\"slug\":\"senior-angular\",\"tags\":[\"java\",\"angular\"]},"
                        + "{\"slug\":\"java-dev\",\"tags\":[]}]}");

        assertThat(result.path("isError").asBoolean()).isFalse();
        assertThat(text(result)).contains("senior-angular = angular, java").contains("java-dev = none");
        JsonNode listed = JSON.readTree(text(callTool("list_resumes", "{}"))).path("resumes");
        assertThat(listed.findValues("tags").toString()).contains("[\"angular\",\"java\"]");
        JsonNode read = callTool("read_resume", "{\"resume\":\"senior-angular\"}");
        assertThat(read.path("content").get(2).path("text").asString()).isEqualTo("Tags: angular, java");
        JsonNode untagged = callTool("read_resume", "{\"resume\":\"java-dev\"}");
        assertThat(untagged.path("content").get(2).path("text").asString()).isEqualTo("Tags: none");
    }

    @Test
    void refusesUnknownTagsAndMissingCvsWithoutChangingAnything() throws Exception {
        resumeService.createDocument(owner, "senior-angular", example(), RevisionAuthor.CLAUDE);

        JsonNode unknown =
                callTool("set_resume_tags", "{\"resumes\":[{\"slug\":\"senior-angular\",\"tags\":[\"cobol\"]}]}");
        JsonNode missing = callTool(
                "set_resume_tags",
                "{\"resumes\":[{\"slug\":\"senior-angular\",\"tags\":[\"java\"]},"
                        + "{\"slug\":\"missing\",\"tags\":[]}]}");

        assertThat(unknown.path("isError").asBoolean()).isTrue();
        assertThat(text(unknown)).contains("\"cobol\" is not a tag");
        assertThat(missing.path("isError").asBoolean()).isTrue();
        assertThat(text(missing)).contains("There is no CV \"missing\"");
        assertThat(jdbc.queryForObject("select count(*) from resume_tags", Integer.class))
                .isZero();
    }

    private static String example() throws Exception {
        return Files.readString(Path.of("../packages/styles/templates/classic/example.json"));
    }

    /** The arguments of write_resume and create_resume. */
    private static String arguments(String resume, String content) {
        return JSON.writeValueAsString(Map.of("resume", resume, "content", content));
    }

    private static String text(JsonNode result) {
        return result.path("content").get(0).path("text").asString();
    }

    /** The content of revision number of senior-angular as Claude sends it: canonical JSON, not jsonb's own text. */
    private String canonicalContent(int number) {
        String stored = jdbc.queryForObject(
                "select content::text from resume_revisions where number = ?", String.class, number);
        return ResumeContentMapper.JSON.writeValueAsString(
                ResumeContentMapper.JSON.readValue(stored, ResumeContent.class));
    }

    private JsonNode callTool(String name, String arguments) throws Exception {
        return call("tools/call", "{\"name\":\"" + name + "\",\"arguments\":" + arguments + "}");
    }

    /** The result of a JSON-RPC request to /mcp. */
    private JsonNode call(String method, String params) throws Exception {
        String body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"" + method + "\",\"params\":" + params + "}";
        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(
                        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/mcp"))
                                .header("Content-Type", "application/json")
                                .header("Accept", "application/json, text/event-stream")
                                .POST(HttpRequest.BodyPublishers.ofString(body))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return JSON.readTree(response.body()).path("result");
    }
}
