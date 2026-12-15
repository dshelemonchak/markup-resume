package io.github.dshelemonchak.markupresume.oauth;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.session.SessionAuthenticationFilter;
import io.github.dshelemonchak.markupresume.session.SessionTokens;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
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
import tools.jackson.databind.json.JsonMapper;

/** The OAuth server for MCP connectors, as a client sees it, next to the Node app's oauth-app.ts it replaces. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
class AuthorizationServerIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final String APP_ORIGIN = "http://localhost:4200";
    private static final String MCP_URL = "http://localhost:8080/mcp";
    private static final String REDIRECT_URI = "https://claude.ai/api/mcp/auth_callback";
    private static final String SESSION_TOKEN = "A".repeat(43);
    private static final String SESSION = SessionAuthenticationFilter.SESSION_COOKIE + "=" + SESSION_TOKEN;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** Each test comes from its own address, through X-Forwarded-For, so the rate limits count tests apart. */
    private static final AtomicInteger addresses = new AtomicInteger();

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();
    private String address;

    @BeforeEach
    void signedInWithNoClients() {
        jdbc.update("delete from oauth2_authorization");
        jdbc.update("delete from oauth2_authorization_consent");
        jdbc.update("delete from oauth2_registered_client");
        jdbc.update("delete from users");
        UUID userId = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
        jdbc.update(
                "insert into sessions (user_id, token_hash, last_seen_at, expires_at) values (?, ?, ?, ?)",
                userId,
                SessionTokens.hash(SESSION_TOKEN).orElseThrow(),
                Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now().plus(Duration.ofDays(30))));
        address = "203.0.113." + addresses.incrementAndGet();
    }

    @Test
    void describesItselfAsTheNodeAppDid() throws Exception {
        HttpResponse<String> response = send(get("/.well-known/oauth-authorization-server"));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(JSON.readValue(response.body(), Map.class))
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        "issuer",
                        APP_ORIGIN,
                        "authorization_endpoint",
                        APP_ORIGIN + "/oauth/authorize",
                        "token_endpoint",
                        APP_ORIGIN + "/oauth/token",
                        "registration_endpoint",
                        APP_ORIGIN + "/oauth/register",
                        "response_types_supported",
                        List.of("code"),
                        "grant_types_supported",
                        List.of("authorization_code", "refresh_token"),
                        "code_challenge_methods_supported",
                        List.of("S256"),
                        "token_endpoint_auth_methods_supported",
                        List.of("none"),
                        "authorization_response_iss_parameter_supported",
                        true));
    }

    @Test
    void registersAPublicClientWithoutAnAccessToken() throws Exception {
        HttpResponse<String> response =
                register("{\"client_name\":\"Claude\",\"redirect_uris\":[\"" + REDIRECT_URI + "\"]}");

        assertThat(response.statusCode()).isEqualTo(201);
        Map<?, ?> client = JSON.readValue(response.body(), Map.class);
        assertThat(client.get("client_id")).isInstanceOf(String.class);
        assertThat(client.get("client_name")).isEqualTo("Claude");
        assertThat(client.get("redirect_uris")).isEqualTo(List.of(REDIRECT_URI));
        assertThat(client.get("token_endpoint_auth_method")).isEqualTo("none");
        assertThat(client.containsKey("client_secret")).isFalse();
    }

    @Test
    void refusesRegistrationsTheNodeAppRefused() throws Exception {
        assertRefused(register("{\"redirect_uris\":[\"http://example.com/cb\"]}"), "invalid_redirect_uri");
        assertRefused(register("{\"redirect_uris\":[\"https://example.com/cb#x\"]}"), "invalid_redirect_uri");
        // SAS refuses an empty list while reading the request, with its own code; Node said invalid_redirect_uri.
        assertRefused(register("{\"redirect_uris\":[]}"), "invalid_request");
        String elevenUris = IntStream.rangeClosed(1, 11)
                .mapToObj(n -> "\"https://example.com/" + n + "\"")
                .collect(Collectors.joining(","));
        assertRefused(register("{\"redirect_uris\":[" + elevenUris + "]}"), "invalid_redirect_uri");
        assertRefused(
                register("{\"redirect_uris\":[\"" + REDIRECT_URI
                        + "\"],\"token_endpoint_auth_method\":\"client_secret_basic\"}"),
                "invalid_client_metadata");
    }

    @Test
    void takesAClientThroughSignInAndConsentToTokensThatRotate() throws Exception {
        String clientId = registeredClient();
        String verifier = codeVerifier();
        String query = authorizationQuery(clientId, verifier, "&resource=" + encode(MCP_URL));

        HttpResponse<String> signedOut = send(get("/oauth/authorize?" + query));
        assertThat(signedOut.statusCode()).isEqualTo(302);
        String toSignIn = location(signedOut);
        assertThat(toSignIn).startsWith("/auth/github?returnTo=");
        assertThat(decode(toSignIn.substring("/auth/github?returnTo=".length())))
                .isEqualTo("/oauth/authorize?" + query);

        HttpResponse<String> consent = send(get(consentPage(query)).header("Cookie", SESSION));
        assertThat(consent.statusCode()).isEqualTo(200);
        assertThat(consent.headers().firstValue("Content-Security-Policy"))
                .hasValue("default-src 'none'; style-src 'unsafe-inline'; form-action 'self' https://claude.ai;"
                        + " frame-ancestors 'none'");
        assertThat(consent.headers().firstValue("X-Frame-Options")).hasValue("DENY");
        assertThat(consent.headers().firstValue("Cache-Control")).hasValue("no-store");
        assertThat(consent.headers().firstValue("Referrer-Policy")).hasValue("same-origin");
        assertThat(consent.headers().allValues("Set-Cookie"))
                .as("no HttpSession")
                .isEmpty();
        assertThat(consent.body()).contains("<h1>Connect An MCP client?</h1>", " as Alex.", "<code>claude.ai</code>");

        HttpResponse<String> allowed = answer(clientId, hiddenState(consent.body()), true);
        assertThat(allowed.statusCode()).isEqualTo(302);
        String back = location(allowed);
        assertThat(back).startsWith(REDIRECT_URI + "?code=");
        assertThat(queryParameter(back, "state")).isEqualTo("client-state");
        assertThat(queryParameter(back, "iss")).isEqualTo(APP_ORIGIN);

        HttpResponse<String> issued = token(Map.of(
                "grant_type", "authorization_code",
                "code", queryParameter(back, "code"),
                "redirect_uri", REDIRECT_URI,
                "client_id", clientId,
                "code_verifier", verifier,
                "resource", MCP_URL));
        assertThat(issued.statusCode()).isEqualTo(200);
        Map<?, ?> tokens = JSON.readValue(issued.body(), Map.class);
        assertThat(tokens.get("token_type")).isEqualTo("Bearer");
        assertThat((Integer) tokens.get("expires_in")).isBetween(3590, 3600);
        assertThat(tokens.get("access_token")).isInstanceOf(String.class);
        String refreshToken = (String) tokens.get("refresh_token");
        assertThat(refreshToken).isNotBlank();

        Map<String, String> refresh =
                Map.of("grant_type", "refresh_token", "refresh_token", refreshToken, "client_id", clientId);
        HttpResponse<String> refreshed = token(refresh);
        assertThat(refreshed.statusCode()).isEqualTo(200);
        Map<?, ?> rotated = JSON.readValue(refreshed.body(), Map.class);
        assertThat(rotated.get("refresh_token")).isNotNull().isNotEqualTo(refreshToken);
        assertThat(rotated.get("access_token")).isNotEqualTo(tokens.get("access_token"));

        assertRefused(token(refresh), "invalid_grant");
        assertThat(jdbc.queryForList("select authorization_code_value, access_token_value, refresh_token_value"
                                + " from oauth2_authorization")
                        .getFirst()
                        .values())
                .as("only hashes are stored")
                .allSatisfy(stored -> assertThat((String) stored).matches("sha256:[0-9a-f]{64}"));
    }

    @Test
    void refusesACodeForTheWrongVerifierOrRedirectUriOrASecondTime() throws Exception {
        String clientId = registeredClient();
        String verifier = codeVerifier();
        String code = approvedCode(clientId, verifier);
        Map<String, String> exchange = new LinkedHashMap<>(Map.of(
                "grant_type", "authorization_code",
                "code", code,
                "redirect_uri", REDIRECT_URI,
                "client_id", clientId,
                "code_verifier", verifier));

        assertRefused(token(with(exchange, "code_verifier", codeVerifier())), "invalid_grant");
        assertRefused(token(with(exchange, "redirect_uri", "https://claude.ai/other")), "invalid_grant");
        assertRefused(token(with(exchange, "resource", "https://elsewhere.example/mcp")), "invalid_target");

        String secondCode = codeWithoutConsent(clientId, verifier);
        assertThat(token(with(exchange, "code", secondCode)).statusCode()).isEqualTo(200);
        assertRefused(token(with(exchange, "code", secondCode)), "invalid_grant");
    }

    @Test
    void sendsAnotherResourceBackToTheClientAsInvalidTarget() throws Exception {
        String clientId = registeredClient();
        String query = authorizationQuery(clientId, codeVerifier(), "&resource=" + encode("https://elsewhere/mcp"));

        HttpResponse<String> response = send(get("/oauth/authorize?" + query).header("Cookie", SESSION));

        assertThat(response.statusCode()).isEqualTo(302);
        String back = location(response);
        assertThat(back).startsWith(REDIRECT_URI + "?");
        assertThat(queryParameter(back, "error")).isEqualTo("invalid_target");
        assertThat(queryParameter(back, "state")).isEqualTo("client-state");
        assertThat(queryParameter(back, "iss")).isEqualTo(APP_ORIGIN);
    }

    @Test
    void showsAPageInsteadOfRedirectingToAnUnregisteredAddress() throws Exception {
        String clientId = registeredClient();
        String query = authorizationQuery(clientId, codeVerifier(), "")
                .replace(encode(REDIRECT_URI), encode("https://attacker.example/cb"));

        HttpResponse<String> response = send(get("/oauth/authorize?" + query).header("Cookie", SESSION));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("Content-Type"))
                .hasValueSatisfying(type -> assertThat(type).startsWith("text/html"));
        assertThat(response.body()).contains("does not belong to this app");
    }

    @Test
    void sendsADenialBackAsAccessDeniedAndTakesAnswersOnlyFromItsOwnPage() throws Exception {
        String clientId = registeredClient();
        String query = authorizationQuery(clientId, codeVerifier(), "");
        String state = hiddenState(
                send(get(consentPage(query)).header("Cookie", SESSION)).body());

        HttpResponse<String> crossSite = send(post(
                        "/oauth/authorize",
                        form(Map.of("client_id", clientId, "state", state, "scope", ClientRegistrations.SCOPE)))
                .header("Cookie", SESSION)
                .header("Origin", "https://attacker.example"));
        assertThat(crossSite.statusCode()).isEqualTo(403);

        HttpResponse<String> denied = answer(clientId, state, false);
        assertThat(denied.statusCode()).isEqualTo(302);
        assertThat(queryParameter(location(denied), "error")).isEqualTo("access_denied");
        assertThat(queryParameter(location(denied), "state")).isEqualTo("client-state");
        assertThat(queryParameter(location(denied), "iss")).isEqualTo(APP_ORIGIN);
    }

    @Test
    void limitsAuthorizationRequestsOfOneUserToThirtyAnHourHoweverThePathIsWritten() throws Exception {
        String query = authorizationQuery(registeredClient(), codeVerifier(), "");
        for (int request = 1; request <= 30; request++) {
            assertThat(send(get("/oauth/authorize?" + query).header("Cookie", SESSION))
                            .statusCode())
                    .isNotEqualTo(429);
        }

        assertThat(send(get("/oauth/authorize?" + query).header("Cookie", SESSION))
                        .statusCode())
                .isEqualTo(429);
        assertThat(send(get("/oauth/%61uthorize?" + query).header("Cookie", SESSION))
                        .statusCode())
                .isEqualTo(429);
    }

    @Test
    void limitsRegistrationsToTenAnHourFromOneAddress() throws Exception {
        String body = "{\"redirect_uris\":[\"" + REDIRECT_URI + "\"]}";
        for (int registration = 1; registration <= 10; registration++) {
            assertThat(register(body).statusCode()).isEqualTo(201);
        }

        HttpResponse<String> eleventh = register(body);

        assertThat(eleventh.statusCode()).isEqualTo(429);
        assertThat(eleventh.body())
                .isEqualTo(
                        "{\"error\":\"too_many_requests\",\"error_description\":\"Too many requests. Try again later.\"}");
        assertThat(eleventh.headers().firstValue("Retry-After"))
                .hasValueSatisfying(
                        seconds -> assertThat(Integer.parseInt(seconds)).isBetween(3500, 3600));
        address = "203.0.113.250";
        assertThat(register(body).statusCode()).isEqualTo(201);
    }

    private String registeredClient() throws Exception {
        HttpResponse<String> response = register("{\"redirect_uris\":[\"" + REDIRECT_URI + "\"]}");
        assertThat(response.statusCode()).isEqualTo(201);
        return (String) JSON.readValue(response.body(), Map.class).get("client_id");
    }

    /** Allows on the consent page and takes the code from the redirect back. */
    private String approvedCode(String clientId, String verifier) throws Exception {
        String query = authorizationQuery(clientId, verifier, "");
        String state = hiddenState(
                send(get(consentPage(query)).header("Cookie", SESSION)).body());
        return queryParameter(location(answer(clientId, state, true)), "code");
    }

    /** Once the user has allowed a client, SAS sends the code without asking again. */
    private String codeWithoutConsent(String clientId, String verifier) throws Exception {
        HttpResponse<String> response = send(get("/oauth/authorize?" + authorizationQuery(clientId, verifier, ""))
                .header("Cookie", SESSION));
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(location(response)).startsWith(REDIRECT_URI + "?code=");
        return queryParameter(location(response), "code");
    }

    /** Where GET /oauth/authorize with a session sends the browser: the consent page. */
    private String consentPage(String query) throws Exception {
        HttpResponse<String> response = send(get("/oauth/authorize?" + query).header("Cookie", SESSION));
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(location(response)).startsWith(APP_ORIGIN + "/oauth/consent?");
        return location(response).substring(APP_ORIGIN.length());
    }

    private HttpResponse<String> answer(String clientId, String state, boolean allow) throws Exception {
        Map<String, String> fields = new LinkedHashMap<>(Map.of("client_id", clientId, "state", state));
        if (allow) {
            fields.put("scope", ClientRegistrations.SCOPE);
        } else {
            fields.put("decision", "deny");
        }
        return send(
                post("/oauth/authorize", form(fields)).header("Cookie", SESSION).header("Origin", APP_ORIGIN));
    }

    private static String authorizationQuery(String clientId, String verifier, String more) throws Exception {
        return "response_type=code&client_id=" + encode(clientId) + "&redirect_uri=" + encode(REDIRECT_URI)
                + "&code_challenge=" + s256(verifier) + "&code_challenge_method=S256&state=client-state" + more;
    }

    private HttpResponse<String> register(String body) throws Exception {
        return send(HttpRequest.newBuilder(uri("/oauth/register"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private HttpResponse<String> token(Map<String, String> fields) throws Exception {
        return send(post("/oauth/token", form(fields)));
    }

    private HttpRequest.Builder get(String path) {
        return HttpRequest.newBuilder(uri(path));
    }

    private HttpRequest.Builder post(String path, String form) {
        return HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.header("X-Forwarded-For", address).build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static void assertRefused(HttpResponse<String> response, String error) throws Exception {
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(JSON.readValue(response.body(), Map.class).get("error")).isEqualTo(error);
    }

    private static Map<String, String> with(Map<String, String> fields, String name, String value) {
        Map<String, String> changed = new LinkedHashMap<>(fields);
        changed.put(name, value);
        return changed;
    }

    private static String form(Map<String, String> fields) {
        return fields.entrySet().stream()
                .map(field -> encode(field.getKey()) + "=" + encode(field.getValue()))
                .collect(Collectors.joining("&"));
    }

    private static String hiddenState(String consentPage) {
        Matcher state = Pattern.compile("name=\"state\" value=\"([^\"]+)\"").matcher(consentPage);
        assertThat(state.find()).isTrue();
        return state.group(1);
    }

    private static String location(HttpResponse<String> response) {
        return response.headers().firstValue("Location").orElseThrow();
    }

    private static String queryParameter(String uri, String name) {
        return Arrays.stream(URI.create(uri).getRawQuery().split("&"))
                .filter(parameter -> parameter.startsWith(name + "="))
                .map(parameter -> decode(parameter.substring(name.length() + 1)))
                .findFirst()
                .orElse(null);
    }

    private static String codeVerifier() {
        byte[] random = new byte[32];
        new SecureRandom().nextBytes(random);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    }

    private static String s256(String verifier) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(UTF_8));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, UTF_8);
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, UTF_8);
    }
}
