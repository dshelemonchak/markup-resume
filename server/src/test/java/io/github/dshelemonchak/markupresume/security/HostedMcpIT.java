package io.github.dshelemonchak.markupresume.security;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.resume.ResumeService;
import io.github.dshelemonchak.markupresume.resume.RevisionAuthor;
import io.github.dshelemonchak.markupresume.session.SessionAuthenticationFilter;
import io.github.dshelemonchak.markupresume.session.SessionTokens;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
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
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Hosted MCP (https MCP_URL): every call needs an access token from this app's authorization server. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "markup.mcp-url=" + HostedMcpIT.MCP_URL)
@Testcontainers
class HostedMcpIT {

    static final String MCP_URL = "https://cv.example/mcp";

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
    RegisteredClientRepository registeredClientRepository;

    @Autowired
    OAuth2AuthorizationService authorizationService;

    private RegisteredClient client;
    private UUID alex;

    @BeforeEach
    void alexWithACvAndAConnectedClient() throws Exception {
        jdbc.update("delete from oauth2_authorization");
        jdbc.update("delete from resumes");
        jdbc.update("delete from users");
        alex = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
        String example = Files.readString(Path.of("../packages/styles/templates/classic/example.json"));
        resumeService.createDocument(alex, "senior-angular", example, RevisionAuthor.CLAUDE);
        client = RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId(UUID.randomUUID().toString())
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .clientName("Claude")
                .redirectUri("https://claude.ai/api/mcp/auth_callback")
                .build();
        registeredClientRepository.save(client);
    }

    @Test
    void describesItselfAsTheNodeAppDid() throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(
                        HttpRequest.newBuilder(URI.create(
                                        "http://localhost:" + port + "/.well-known/oauth-protected-resource/mcp"))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(JSON.readValue(response.body(), Map.class))
                .isEqualTo(Map.of(
                        "resource",
                        MCP_URL,
                        "authorization_servers",
                        List.of("http://localhost:4200"),
                        "resource_name",
                        "Markup Résumé"));
    }

    @Test
    void sendsACallWithoutATokenToTheResourceMetadata() throws Exception {
        HttpResponse<String> response = listResumes(null);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("WWW-Authenticate"))
                .hasValue("Bearer resource_metadata=\"https://cv.example/.well-known/oauth-protected-resource/mcp\"");
    }

    @Test
    void actsForTheUserOfTheToken() throws Exception {
        HttpResponse<String> response =
                listResumes(issued(alex, MCP_URL, Instant.now().plus(Duration.ofHours(1))));

        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        String listing = JSON.readTree(response.body())
                .path("result")
                .path("content")
                .get(0)
                .path("text")
                .asString();
        assertThat(listing).contains("\"slug\":\"senior-angular\"");
    }

    @Test
    void refusesTokensThatAreUnknownExpiredForAnotherResourceOrOfAGoneUser() throws Exception {
        Instant inAnHour = Instant.now().plus(Duration.ofHours(1));
        String expired = issued(alex, MCP_URL, Instant.now().minusSeconds(1));
        String elsewhere = issued(alex, "https://elsewhere.example/mcp", inAnHour);
        UUID gone = jdbc.queryForObject("insert into users (name) values ('Sam') returning id", UUID.class);
        String ofGoneUser = issued(gone, MCP_URL, inAnHour);
        jdbc.update("delete from users where id = ?", gone);

        for (String token : new String[] {"unknown", expired, elsewhere, ofGoneUser}) {
            HttpResponse<String> response = listResumes(token);
            assertThat(response.statusCode()).isEqualTo(401);
            assertThat(response.headers().firstValue("WWW-Authenticate"))
                    .hasValueSatisfying(
                            challenge -> assertThat(challenge)
                                    .startsWith("Bearer error=\"invalid_token\"")
                                    .contains(
                                            "resource_metadata=\"https://cv.example/.well-known/oauth-protected-resource/mcp\""));
        }
    }

    @Test
    void showsTheConnectedClientInTheSidebarStatus() throws Exception {
        String token = issued(alex, MCP_URL, Instant.now().plus(Duration.ofHours(1)));
        JsonNode registered = claudeSessions().get(0);
        assertThat(registered.path("client").asString()).isEqualTo("Claude");
        assertThat(registered.path("lastActivityAt").isNull()).isTrue();

        mcp(
                token,
                "initialize",
                "{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},"
                        + "\"clientInfo\":{\"name\":\"claude-ai\",\"version\":\"0.1.0\"}}");
        listResumes(token);

        JsonNode used = claudeSessions().get(0);
        assertThat(used.path("id").asString()).isEqualTo(registered.path("id").asString());
        assertThat(used.path("client").asString()).isEqualTo("claude-ai");
        assertThat(used.path("lastActivityAt").asString()).isNotBlank();
    }

    @Test
    void refusesTheStoredHashOfAValidToken() throws Exception {
        issued(alex, MCP_URL, Instant.now().plus(Duration.ofHours(1)));
        String stored = jdbc.queryForObject("select access_token_value from oauth2_authorization", String.class);

        assertThat(listResumes(stored).statusCode()).isEqualTo(401);
    }

    /** An access token as the authorization server keeps it, for this user and audience, valid until then. */
    private String issued(UUID user, String audience, Instant expiresAt) {
        String value = UUID.randomUUID().toString();
        OAuth2AccessToken token = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, value, expiresAt.minus(Duration.ofHours(1)), expiresAt);
        // Stored as JSON that takes only the collection types SAS lists: HashMap and singletonList are.
        Map<String, Object> claims = new HashMap<>();
        claims.put("aud", Collections.singletonList(audience));
        authorizationService.save(OAuth2Authorization.withRegisteredClient(client)
                .principalName(user.toString())
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .token(token, metadata -> metadata.put(OAuth2Authorization.Token.CLAIMS_METADATA_NAME, claims))
                .refreshToken(new OAuth2RefreshToken(
                        UUID.randomUUID().toString(),
                        token.getIssuedAt(),
                        token.getIssuedAt().plus(Duration.ofDays(30))))
                .build());
        return value;
    }

    /** GET /api/v1/claude/sessions, signed in as Alex. */
    private JsonNode claudeSessions() throws Exception {
        String session = "A".repeat(43);
        jdbc.update("delete from sessions");
        jdbc.update(
                "insert into sessions (user_id, token_hash, last_seen_at, expires_at)"
                        + " values (?, ?, now(), now() + interval '1 day')",
                alex,
                SessionTokens.hash(session).orElseThrow());
        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(
                        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/claude/sessions"))
                                .header("Cookie", SessionAuthenticationFilter.SESSION_COOKIE + "=" + session)
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private HttpResponse<String> mcp(String token, String method, String params) throws Exception {
        return HttpClient.newHttpClient()
                .send(
                        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/mcp"))
                                .header("Content-Type", "application/json")
                                .header("Accept", "application/json, text/event-stream")
                                .header("Authorization", "Bearer " + token)
                                .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\""
                                        + method + "\",\"params\":" + params + "}"))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> listResumes(String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/mcp"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\","
                        + "\"params\":{\"name\":\"list_resumes\",\"arguments\":{}}}"));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
