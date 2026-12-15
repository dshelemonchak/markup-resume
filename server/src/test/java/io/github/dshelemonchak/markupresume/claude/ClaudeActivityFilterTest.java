package io.github.dshelemonchak.markupresume.claude;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class ClaudeActivityFilterTest {

    private static final UUID ALEX = UUID.randomUUID();
    private static final UUID SAM = UUID.randomUUID();
    private static final int READ_BUFFER = 8192;
    private static final byte[] TOOL_CALL = "{\"method\":\"tools/call\"}".getBytes(StandardCharsets.UTF_8);

    private final ClaudeSessions claudeSessions = mock(ClaudeSessions.class);
    private final MovingClock clock = new MovingClock();
    private final ClaudeActivityFilter filter = new ClaudeActivityFilter(claudeSessions, clock);
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @BeforeEach
    void alexIsSignedIn() {
        signIn(ALEX);
    }

    private static void signIn(UUID id) {
        CurrentUser user = new CurrentUser(id, "User");
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, List.of()));
    }

    private static MockHttpServletRequest jsonPost(byte[] body) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp");
        request.setContentType("application/json");
        request.setContent(body);
        return request;
    }

    @AfterEach
    void nobodyIsSignedIn() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void refusesADeclaredBodyOverTheCapWithoutCallingTheChain() throws Exception {
        MockHttpServletRequest request = jsonPost(new byte[ClaudeActivityFilter.MAX_BODY_BYTES + 1]);
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).isEqualTo("{\"error\":\"payload-too-large\"}");
        verifyNoInteractions(chain);
        verifyNoInteractions(claudeSessions);
    }

    @Test
    void stopsReadingAChunkedBodyOverTheCapAndAnswers413() throws Exception {
        CountingRequest request = new CountingRequest(new byte[10 * ClaudeActivityFilter.MAX_BODY_BYTES]);

        filter.doFilter(request, response, (in, out) -> {
            byte[] buffer = new byte[READ_BUFFER];
            while (in.getInputStream().read(buffer) != -1) {}
        });

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).isEqualTo("{\"error\":\"payload-too-large\"}");
        assertThat(request.consumed.get()).isLessThanOrEqualTo(ClaudeActivityFilter.MAX_BODY_BYTES + READ_BUFFER);
        verifyNoInteractions(claudeSessions);
    }

    @Test
    void passesASmallToolCallOnAndReportsTheActivity() throws Exception {
        MockHttpServletRequest request = jsonPost(TOOL_CALL);
        AtomicInteger read = new AtomicInteger();

        filter.doFilter(
                request, response, (in, out) -> read.set(in.getInputStream().readAllBytes().length));

        assertThat(read).hasValue(23);
        assertThat(response.getStatus()).isEqualTo(200);
        verify(claudeSessions).toolCalled(ALEX, ClaudeSessions.LOCAL_CONNECTION);
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/json", "Application/JSON", "application/json; charset=UTF-8"})
    void acceptsAJsonPost(String contentType) throws Exception {
        MockHttpServletRequest request = jsonPost(TOOL_CALL);
        request.setContentType(contentType);
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/x-www-form-urlencoded", "text/plain", "multipart/form-data; boundary=x", "?"})
    void refusesAPostThatIsNotJsonWithoutReadingIt(String contentType) throws Exception {
        MockHttpServletRequest request = jsonPost("text=1".getBytes(StandardCharsets.UTF_8));
        request.setContentType(contentType);
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(415);
        assertThat(response.getContentAsString()).isEqualTo("{\"error\":\"unsupported-media-type\"}");
        verifyNoInteractions(chain);
    }

    @Test
    void refusesAPostWithABodyAndNoContentType() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp");
        request.setContent(TOOL_CALL);
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(415);
        verifyNoInteractions(chain);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "DELETE", "OPTIONS"})
    void passesOtherMethodsWithoutAContentType(String method) throws Exception {
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(new MockHttpServletRequest(method, "/mcp"), response, chain);

        verify(chain).doFilter(any(), any());
    }

    @Test
    void answersBusyToTheRequestOverTheServerWideLimit() throws Exception {
        try (HeldRequests held = new HeldRequests(ClaudeActivityFilter.MAX_IN_FLIGHT)) {
            for (int i = 0; i < ClaudeActivityFilter.MAX_IN_FLIGHT; i++) {
                held.start(UUID.randomUUID());
            }
            held.awaitAllInside();
            signIn(UUID.randomUUID());
            FilterChain chain = mock(FilterChain.class);

            filter.doFilter(jsonPost(TOOL_CALL), response, chain);

            assertThat(response.getStatus()).isEqualTo(503);
            assertThat(response.getHeader("Retry-After")).isEqualTo("2");
            assertThat(response.getContentAsString()).isEqualTo("{\"error\":\"busy\"}");
            verifyNoInteractions(chain);
        }
        assertThat(filter.inFlightByUser).isEmpty();
        assertThat(passes(ALEX)).isTrue();
    }

    @Test
    void answersBusyToTheUsersRequestOverTheirLimitWhileAnotherUserPasses() throws Exception {
        try (HeldRequests held = new HeldRequests(ClaudeActivityFilter.MAX_IN_FLIGHT_PER_USER)) {
            for (int i = 0; i < ClaudeActivityFilter.MAX_IN_FLIGHT_PER_USER; i++) {
                held.start(ALEX);
            }
            held.awaitAllInside();

            assertThat(passes(ALEX)).isFalse();
            assertThat(passes(SAM)).isTrue();
        }
        assertThat(filter.inFlightByUser).isEmpty();
        assertThat(passes(ALEX)).isTrue();
    }

    @Test
    void releasesThePermitsWhenTheChainThrows() throws Exception {
        for (int i = 0; i <= ClaudeActivityFilter.MAX_IN_FLIGHT; i++) {
            assertThatThrownBy(() -> filter.doFilter(jsonPost(TOOL_CALL), new MockHttpServletResponse(), (in, out) -> {
                        throw new IllegalStateException("broken");
                    }))
                    .hasMessage("broken");
        }

        assertThat(filter.inFlightByUser).isEmpty();
        assertThat(passes(ALEX)).isTrue();
    }

    @Test
    void releasesThePermitsAfterAnOverflowingBody() throws Exception {
        for (int i = 0; i <= ClaudeActivityFilter.MAX_IN_FLIGHT; i++) {
            MockHttpServletResponse overflowed = new MockHttpServletResponse();
            filter.doFilter(
                    new CountingRequest(new byte[2 * ClaudeActivityFilter.MAX_BODY_BYTES]),
                    overflowed,
                    (in, out) -> in.getInputStream().readAllBytes());
            assertThat(overflowed.getStatus()).isEqualTo(413);
        }

        assertThat(filter.inFlightByUser).isEmpty();
        assertThat(passes(ALEX)).isTrue();
    }

    @Test
    void answers408ToABodyStillDribblingInAfterTheDeadlineAndReleasesThePermits() throws Exception {
        Duration perByte = ClaudeActivityFilter.MAX_BODY_READ_TIME.dividedBy(TOOL_CALL.length / 2);
        for (int i = 0; i <= ClaudeActivityFilter.MAX_IN_FLIGHT; i++) {
            MockHttpServletResponse timedOut = new MockHttpServletResponse();
            filter.doFilter(
                    new DribblingRequest(TOOL_CALL, perByte),
                    timedOut,
                    (in, out) -> in.getInputStream().readAllBytes());
            assertThat(timedOut.getStatus()).isEqualTo(408);
            assertThat(timedOut.getContentAsString()).isEqualTo("{\"error\":\"request-timeout\"}");
        }

        verifyNoInteractions(claudeSessions);
        assertThat(filter.inFlightByUser).isEmpty();
        assertThat(passes(ALEX)).isTrue();
    }

    @Test
    void passesASlowBodyThatArrivesWithinTheDeadline() throws Exception {
        Duration perByte = ClaudeActivityFilter.MAX_BODY_READ_TIME.dividedBy(TOOL_CALL.length + 1);
        AtomicInteger read = new AtomicInteger();

        filter.doFilter(
                new DribblingRequest(TOOL_CALL, perByte),
                response,
                (in, out) -> read.set(in.getInputStream().readAllBytes().length));

        assertThat(read).hasValue(TOOL_CALL.length);
        assertThat(response.getStatus()).isEqualTo(200);
        verify(claudeSessions).toolCalled(ALEX, ClaudeSessions.LOCAL_CONNECTION);
        assertThat(filter.inFlightByUser).isEmpty();
    }

    private boolean passes(UUID user) throws Exception {
        signIn(user);
        AtomicBoolean reached = new AtomicBoolean();
        filter.doFilter(jsonPost(TOOL_CALL), new MockHttpServletResponse(), (in, out) -> reached.set(true));
        return reached.get();
    }

    private final class HeldRequests implements AutoCloseable {

        private final CountDownLatch inside;
        private final CountDownLatch release = new CountDownLatch(1);
        private final ExecutorService threads = Executors.newCachedThreadPool();
        private final List<Future<?>> requests = new ArrayList<>();

        HeldRequests(int count) {
            inside = new CountDownLatch(count);
        }

        void start(UUID user) {
            requests.add(threads.submit(() -> {
                signIn(user);
                filter.doFilter(jsonPost(TOOL_CALL), new MockHttpServletResponse(), (in, out) -> {
                    inside.countDown();
                    try {
                        release.await();
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                });
                return null;
            }));
        }

        void awaitAllInside() throws InterruptedException {
            assertThat(inside.await(5, TimeUnit.SECONDS)).isTrue();
        }

        @Override
        public void close() throws Exception {
            release.countDown();
            for (Future<?> request : requests) {
                request.get(5, TimeUnit.SECONDS);
            }
            threads.shutdown();
        }
    }

    private static final class CountingRequest extends MockHttpServletRequest {

        final AtomicInteger consumed = new AtomicInteger();
        private final byte[] body;

        CountingRequest(byte[] body) {
            super("POST", "/mcp");
            setContentType("application/json");
            this.body = body;
        }

        @Override
        public long getContentLengthLong() {
            return -1;
        }

        @Override
        public ServletInputStream getInputStream() {
            return new ServletInputStream() {
                @Override
                public int read() throws IOException {
                    byte[] one = new byte[1];
                    return read(one, 0, 1) == -1 ? -1 : one[0] & 0xff;
                }

                @Override
                public int read(byte[] target, int offset, int length) {
                    int done = consumed.get();
                    if (done >= body.length) {
                        return -1;
                    }
                    int count = Math.min(length, Math.min(READ_BUFFER, body.length - done));
                    consumed.addAndGet(count);
                    return count;
                }

                @Override
                public boolean isFinished() {
                    return consumed.get() >= body.length;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(jakarta.servlet.ReadListener listener) {}
            };
        }
    }

    private static final class MovingClock extends Clock {

        private Instant now = Instant.parse("2026-12-15T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private final class DribblingRequest extends MockHttpServletRequest {

        private final byte[] body;
        private final Duration perByte;
        private int sent;

        DribblingRequest(byte[] body, Duration perByte) {
            super("POST", "/mcp");
            setContentType("application/json");
            this.body = body;
            this.perByte = perByte;
        }

        @Override
        public long getContentLengthLong() {
            return body.length;
        }

        @Override
        public ServletInputStream getInputStream() {
            return new ServletInputStream() {
                @Override
                public int read() {
                    if (sent >= body.length) {
                        return -1;
                    }
                    clock.advance(perByte);
                    return body[sent++] & 0xff;
                }

                @Override
                public int read(byte[] target, int offset, int length) {
                    int next = read();
                    if (next == -1) {
                        return -1;
                    }
                    target[offset] = (byte) next;
                    return 1;
                }

                @Override
                public boolean isFinished() {
                    return sent >= body.length;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(jakarta.servlet.ReadListener listener) {}
            };
        }
    }
}
