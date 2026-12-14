package io.github.dshelemonchak.markupresume.claude;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class ClaudeActivityFilterTest {

    private static final UUID ALEX = UUID.randomUUID();
    private static final int READ_BUFFER = 8192;

    private final ClaudeSessions claudeSessions = mock(ClaudeSessions.class);
    private final ClaudeActivityFilter filter = new ClaudeActivityFilter(claudeSessions);
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @BeforeEach
    void alexIsSignedIn() {
        CurrentUser alex = new CurrentUser(ALEX, "Alex");
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(alex, null, List.of()));
    }

    @AfterEach
    void nobodyIsSignedIn() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void refusesADeclaredBodyOverTheCapWithoutCallingTheChain() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp");
        request.setContent(new byte[ClaudeActivityFilter.MAX_BODY_BYTES + 1]);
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
            while (in.getInputStream().read(buffer) != -1) {
                // the MCP server reads the whole body
            }
        });

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).isEqualTo("{\"error\":\"payload-too-large\"}");
        assertThat(request.consumed.get()).isLessThanOrEqualTo(ClaudeActivityFilter.MAX_BODY_BYTES + READ_BUFFER);
        verifyNoInteractions(claudeSessions);
    }

    @Test
    void passesASmallToolCallOnAndReportsTheActivity() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp");
        request.setContent("{\"method\":\"tools/call\"}".getBytes(StandardCharsets.UTF_8));
        AtomicInteger read = new AtomicInteger();

        filter.doFilter(
                request, response, (in, out) -> read.set(in.getInputStream().readAllBytes().length));

        assertThat(read).hasValue(23);
        assertThat(response.getStatus()).isEqualTo(200);
        verify(claudeSessions).toolCalled(ALEX, ClaudeSessions.LOCAL_CONNECTION);
    }

    private static final class CountingRequest extends MockHttpServletRequest {

        final AtomicInteger consumed = new AtomicInteger();
        private final byte[] body;

        CountingRequest(byte[] body) {
            super("POST", "/mcp");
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
}
