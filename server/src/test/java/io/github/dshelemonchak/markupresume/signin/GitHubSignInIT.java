package io.github.dshelemonchak.markupresume.signin;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Signing in with GitHub and out again, as the Node app's /auth routes do it, against a stand-in for GitHub. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(OutputCaptureExtension.class)
@Testcontainers
class GitHubSignInIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final String APP_ORIGIN = "http://localhost:4200";
    private static final String ALEX =
            "{\"id\":1001,\"login\":\"alex\",\"name\":\"Alex\",\"email\":\"alex@example.com\"}";
    private static final String BLAIR = "{\"id\":1002,\"login\":\"blair\",\"name\":\"Blair\",\"email\":null}";
    private static final String CASEY = "{\"id\":1003,\"login\":\"casey\",\"name\":\"Casey\",\"email\":null}";
    private static final String STRANGER = "{\"id\":9999,\"login\":\"stranger\",\"name\":null,\"email\":null}";
    private static final String CONSENT_PAGE = "/oauth/authorize?client_id=claude&redirect_uri=https%3A%2F%2Fclaude.ai";

    /** GitHub's token endpoint and GET /user: any code is good, and the user is whoever the test says. */
    private static final HttpServer gitHub = startGitHub();

    private static volatile String gitHubUser = ALEX;

    /** The form the app last sent to GitHub's token endpoint. */
    private static volatile String tokenRequest;

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();

    /** The cookies of the last start, as the browser sends them back on the callback. */
    private String codeVerifierCookie;

    private String returnToCookie;

    @DynamicPropertySource
    static void signInWithTheStandIn(DynamicPropertyRegistry properties) {
        String gitHubUrl = "http://localhost:" + gitHub.getAddress().getPort();
        properties.add("spring.security.oauth2.client.provider.github.token-uri", () -> gitHubUrl + "/token");
        properties.add("spring.security.oauth2.client.provider.github.user-info-uri", () -> gitHubUrl + "/user");
        properties.add("markup.allowed-github-ids", () -> "1001, 1002, 1003");
        properties.add("markup.max-users", () -> "2");
    }

    @BeforeEach
    void noUsersAndAlexOnGitHub() {
        jdbc.update("delete from users");
        gitHubUser = ALEX;
    }

    @AfterAll
    static void stopGitHub() {
        gitHub.stop(0);
    }

    @Test
    void startsBySendingTheBrowserToGitHubWithAStateAndACodeChallenge() throws Exception {
        HttpResponse<String> response = get("/auth/github", "");

        assertThat(response.statusCode()).isEqualTo(302);
        String location = response.headers().firstValue("Location").orElseThrow();
        assertThat(location).startsWith("https://github.com/login/oauth/authorize?");
        assertThat(queryParameter(location, "client_id")).isEqualTo("test-client-id");
        assertThat(queryParameter(location, "scope")).isEqualTo("read:user");
        assertThat(queryParameter(location, "redirect_uri")).isEqualTo(APP_ORIGIN + "/auth/github/callback");
        String state = queryParameter(location, "state");
        assertThat(setCookie(response, SignInCookies.STATE))
                .startsWith(SignInCookies.STATE + "=" + state + ";")
                .contains("Max-Age=600", "Secure", "HttpOnly", "SameSite=Lax", "Path=/");
        String codeVerifier = cookieValue(setCookie(response, SignInCookies.CODE_VERIFIER));
        assertThat(setCookie(response, SignInCookies.CODE_VERIFIER))
                .contains("Max-Age=600", "Secure", "HttpOnly", "SameSite=Lax", "Path=/");
        assertThat(queryParameter(location, "code_challenge_method")).isEqualTo("S256");
        assertThat(queryParameter(location, "code_challenge")).isEqualTo(s256(codeVerifier));
    }

    @Test
    void refusesACallbackThatThisBrowserDidNotStart() throws Exception {
        String state = startSignIn("");
        String stateCookie = SignInCookies.STATE + "=" + state + "; " + codeVerifierCookie;

        assertFailed(get("/auth/github/callback?code=good", stateCookie));
        assertFailed(get("/auth/github/callback?code=good&state=forged", stateCookie));
        assertFailed(get("/auth/github/callback?code=good&state=" + encode(state), ""));
        assertFailed(get("/auth/github/callback?code=good&state=" + encode(state), SignInCookies.STATE + "=" + state));
        assertFailed(get("/auth/github/callback?state=" + encode(state), stateCookie));
        assertFailed(get("/auth/github/callback?error=access_denied&state=" + encode(state), stateCookie));
        assertThat(jdbc.queryForObject("select count(*) from users", Integer.class))
                .isZero();
    }

    @Test
    void logsAForgedCallbackWithoutAStackTrace(CapturedOutput output) throws Exception {
        assertFailed(get("/auth/github/callback?code=good&state=forged", ""));

        assertThat(output.getOut()).contains("Signing in with GitHub failed: ").doesNotContain("\tat ");
    }

    @Test
    void provesToGitHubThatTheCodeIsThisBrowsers() throws Exception {
        signIn("");

        assertThat(parameter(tokenRequest, "code")).isEqualTo("good");
        assertThat(parameter(tokenRequest, "code_verifier"))
                .isEqualTo(codeVerifierCookie.split("=", 2)[1]);
    }

    @Test
    void turnsAwayWhoIsNotOnTheAllowlistBeforeCreatingAUser() throws Exception {
        gitHubUser = STRANGER;

        HttpResponse<String> response = signIn("");

        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("Location")).hasValue("/?signIn=not-allowed");
        assertThat(setCookie(response, "__Host-session")).isNull();
        assertThat(jdbc.queryForObject("select count(*) from users", Integer.class))
                .isZero();
    }

    @Test
    void turnsAwayANewUserAtTheUserLimitWithoutStoringAnythingAndStillLetsInAnExistingOne() throws Exception {
        signIn("");
        gitHubUser = BLAIR;
        signIn("");
        gitHubUser = CASEY;

        HttpResponse<String> turnedAway = signIn("");

        assertThat(turnedAway.statusCode()).isEqualTo(302);
        assertThat(turnedAway.headers().firstValue("Location")).hasValue("/?signIn=closed");
        assertThat(setCookie(turnedAway, "__Host-session")).isNull();
        assertThat(jdbc.queryForObject("select count(*) from users", Integer.class))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject(
                        "select count(*) from user_identities where provider_user_id = '1003'", Integer.class))
                .isZero();

        gitHubUser = BLAIR;
        HttpResponse<String> existing = signIn("");

        assertThat(existing.headers().firstValue("Location")).hasValue("/");
        assertThat(setCookie(existing, "__Host-session")).isNotNull();
    }

    @Test
    void createsTheUserOnTheFirstSignInAndStartsANewSessionOnEach() throws Exception {
        HttpResponse<String> first = signIn("");

        assertThat(first.statusCode()).isEqualTo(302);
        assertThat(first.headers().firstValue("Location")).hasValue("/");
        assertThat(setCookie(first, "__Host-session"))
                .matches("__Host-session=[A-Za-z0-9_-]{43};.*")
                // 30 days, give or take the second the sign-in took.
                .containsPattern("; Max-Age=259(1999|2000); Expires=")
                .contains("Secure", "HttpOnly", "SameSite=Lax", "Path=/");
        assertThat(first.headers().allValues("Set-Cookie")).noneMatch(cookie -> cookie.startsWith("JSESSIONID"));
        UUID alex = jdbc.queryForObject("""
                select users.id from users
                join user_identities on user_identities.user_id = users.id
                where user_identities.provider = 'github' and user_identities.provider_user_id = '1001'
                  and users.name = 'Alex' and users.email = 'alex@example.com'
                """, UUID.class);

        HttpResponse<String> second = signIn("");

        assertThat(setCookie(second, "__Host-session")).isNotEqualTo(setCookie(first, "__Host-session"));
        assertThat(jdbc.queryForList("select id from users", UUID.class)).containsExactly(alex);
        assertThat(jdbc.queryForObject("select count(*) from sessions where user_id = ?", Integer.class, alex))
                .isEqualTo(2);
    }

    @Test
    void opensTheApiWithTheSessionItStarted() throws Exception {
        String session = sessionCookie(signIn(""));

        HttpResponse<String> user = get("/api/v1/user", session);

        assertThat(user.statusCode()).isEqualTo(200);
        assertThat(user.body()).isEqualTo("{\"name\":\"Alex\"}");
    }

    @Test
    void goesBackToTheConsentPageThatSentTheBrowser() throws Exception {
        HttpResponse<String> response = signIn("?returnTo=" + encode(CONSENT_PAGE));

        assertThat(response.headers().firstValue("Location")).hasValue(CONSENT_PAGE);
    }

    @Test
    void ignoresAnAddressToGoBackToThatIsNotTheConsentPage() throws Exception {
        for (String elsewhere :
                List.of("https://evil.example/", "//evil.example/oauth/authorize?", "/oauth/authorize?\\")) {
            HttpResponse<String> response = signIn("?returnTo=" + encode(elsewhere));

            assertThat(response.headers().firstValue("Location")).hasValue("/");
        }
    }

    @Test
    void signsOutOnTheServerAndInTheBrowser() throws Exception {
        String session = sessionCookie(signIn(""));

        HttpResponse<String> response = post("/auth/logout", session, APP_ORIGIN);

        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(setCookie(response, "__Host-session"))
                .startsWith("__Host-session=;")
                .contains("Max-Age=0");
        assertThat(jdbc.queryForObject("select count(*) from sessions", Integer.class))
                .isZero();
        assertThat(get("/api/v1/user", session).statusCode()).isEqualTo(401);
    }

    @Test
    void signsOutOnlyFromTheAppsOwnPages() throws Exception {
        String session = sessionCookie(signIn(""));

        assertThat(post("/auth/logout", session, "https://evil.example").statusCode())
                .isEqualTo(403);
        assertThat(jdbc.queryForObject("select count(*) from sessions", Integer.class))
                .isEqualTo(1);
    }

    /** Starts signing in and comes back from GitHub with a code and the state, as the browser would. */
    private HttpResponse<String> signIn(String query) throws Exception {
        String state = startSignIn(query);
        String cookies = SignInCookies.STATE + "=" + state + "; " + codeVerifierCookie
                + (returnToCookie == null ? "" : "; " + returnToCookie);
        return get("/auth/github/callback?code=good&state=" + encode(state), cookies);
    }

    private String startSignIn(String query) throws Exception {
        HttpResponse<String> start = get("/auth/github" + query, "");
        codeVerifierCookie = setCookie(start, SignInCookies.CODE_VERIFIER).split(";")[0];
        String returnTo = setCookie(start, SignInCookies.RETURN_TO);
        returnToCookie = returnTo == null || returnTo.contains("Max-Age=0") ? null : returnTo.split(";")[0];
        return queryParameter(start.headers().firstValue("Location").orElseThrow(), "state");
    }

    private static void assertFailed(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("Location")).hasValue("/?signIn=failed");
        assertThat(setCookie(response, SignInCookies.STATE)).contains("Max-Age=0");
    }

    private HttpResponse<String> get(String path, String cookies) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (!cookies.isEmpty()) {
            request.header("Cookie", cookies);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, String cookies, String origin) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Cookie", cookies)
                .header("Origin", origin)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    /** The Set-Cookie header for this cookie, or null. */
    private static String setCookie(HttpResponse<?> response, String name) {
        return response.headers().allValues("Set-Cookie").stream()
                .filter(cookie -> cookie.startsWith(name + "="))
                .findFirst()
                .orElse(null);
    }

    /** The session cookie a sign-in set, as the browser sends it back. */
    private static String sessionCookie(HttpResponse<?> signIn) {
        return setCookie(signIn, "__Host-session").split(";")[0];
    }

    private static String queryParameter(String url, String name) {
        return parameter(URI.create(url).getRawQuery(), name);
    }

    /** A parameter of a query string or a form. */
    private static String parameter(String encoded, String name) {
        return Arrays.stream(encoded.split("&"))
                .map(parameter -> parameter.split("=", 2))
                .filter(parameter -> parameter[0].equals(name))
                .map(parameter -> URLDecoder.decode(parameter[1], UTF_8))
                .findFirst()
                .orElse(null);
    }

    private static String cookieValue(String setCookie) {
        return setCookie.split(";")[0].split("=", 2)[1];
    }

    /** The code challenge of a verifier: base64url of its SHA-256, without padding (RFC 7636). */
    private static String s256(String codeVerifier) throws Exception {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(MessageDigest.getInstance("SHA-256").digest(codeVerifier.getBytes(US_ASCII)));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, UTF_8);
    }

    private static HttpServer startGitHub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/token", exchange -> {
                tokenRequest = new String(exchange.getRequestBody().readAllBytes(), UTF_8);
                answer(exchange, """
                        {"access_token":"gho_test","token_type":"bearer","scope":"read:user"}""");
            });
            server.createContext("/user", exchange -> answer(exchange, gitHubUser));
            server.start();
            return server;
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static void answer(HttpExchange exchange, String json) throws IOException {
        byte[] body = json.getBytes(UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }
}
