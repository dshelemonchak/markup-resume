package io.github.dshelemonchak.markupresume.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "markup.owner-github-id=1234")
@Testcontainers
class ApplicationMcpToolsIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void anOwnerSignedInWithGitHub() {
        jdbc.update("delete from applications");
        jdbc.update("delete from resumes");
        jdbc.update("delete from users");
        UUID owner = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
        jdbc.update(
                "insert into user_identities (user_id, provider, provider_user_id) values (?, 'github', '1234')",
                owner);
    }

    @Test
    void registersBothToolsAndTheRowSchemaNamesNoReplyAndOnlyCompanyIsRequired() throws Exception {
        JsonNode tools = call("tools/list", "{}").path("tools");
        JsonNode importTool = tool(tools, "import_applications");

        assertThat(tool(tools, "list_applications").path("name").asString()).isEqualTo("list_applications");
        JsonNode row = importTool
                .path("inputSchema")
                .path("properties")
                .path("applications")
                .path("items");
        assertThat(row.path("required")).extracting(JsonNode::asString).containsExactly("company");
        assertThat(row.path("properties").path("status").path("description").asString())
                .contains("saved", "applied", "interview", "offer", "rejected", "noReply");
        assertThat(row.path("properties").path("status").has("enum")).isFalse();
    }

    @Test
    void importsRowsWithNoReplyAndListsThemBack() throws Exception {
        JsonNode imported = callTool("import_applications", """
                {"applications":[{"company":"Acme","position":"Dev","status":"noReply","appliedAt":"2026-03-05"}]}
                """);

        assertThat(imported.path("isError").asBoolean()).isFalse();
        JsonNode row = JSON.readTree(
                        imported.path("content").get(0).path("text").asString())
                .path("rows")
                .get(0);
        assertThat(row.path("outcome").asString()).isEqualTo("created");

        JsonNode listed = JSON.readTree(callTool("list_applications", "{}")
                        .path("content")
                        .get(0)
                        .path("text")
                        .asString())
                .path("applications")
                .get(0);
        assertThat(listed.path("id").asString()).isEqualTo(row.path("id").asString());
        assertThat(listed.path("status").asString()).isEqualTo("noReply");
        assertThat(listed.path("appliedAt").asString()).isEqualTo("2026-03-05T00:00:00.000Z");
    }

    @Test
    void answersConflictWithBothVersionsAndAnErrorForAnUnknownStatus() throws Exception {
        callTool(
                "import_applications",
                "{\"applications\":[{\"company\":\"Acme\",\"position\":\"Dev\",\"appliedAt\":\"2026-03-05\"}]}");

        JsonNode conflict = callTool(
                "import_applications",
                "{\"applications\":[{\"company\":\"Acme\",\"position\":\"Dev\",\"appliedAt\":\"2026-03-05\",\"status\":\"offer\"}]}");
        JsonNode rejected =
                callTool("import_applications", "{\"applications\":[{\"company\":\"Acme\",\"status\":\"ghosted\"}]}");

        JsonNode row = JSON.readTree(
                        conflict.path("content").get(0).path("text").asString())
                .path("rows")
                .get(0);
        assertThat(row.path("outcome").asString()).isEqualTo("conflict");
        assertThat(row.path("existing").get(0).path("status").asString()).isEqualTo("saved");
        assertThat(row.path("submitted").path("status").asString()).isEqualTo("offer");
        assertThat(rejected.path("isError").asBoolean()).isTrue();
        assertThat(rejected.path("content").get(0).path("text").asString())
                .startsWith("Nothing was imported:")
                .contains("row 1: status must be one of");
    }

    private static JsonNode tool(JsonNode tools, String name) {
        for (JsonNode tool : tools) {
            if (tool.path("name").asString().equals(name)) {
                return tool;
            }
        }
        throw new AssertionError("no tool " + name);
    }

    private JsonNode callTool(String name, String arguments) throws Exception {
        return call("tools/call", "{\"name\":\"" + name + "\",\"arguments\":" + arguments + "}");
    }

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
