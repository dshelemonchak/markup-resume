package io.github.dshelemonchak.markupresume.pdf;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.util.FileSystemUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * One headless Chromium with a minimal Chrome DevTools Protocol client (ADR-0008). Chromium opens its DevTools on a
 * port of its own choosing ({@code --remote-debugging-port=0}) and names the WebSocket address on stderr; the
 * client talks to it with the JDK's WebSocket. Everything it waits for shares one deadline, and closing it kills
 * Chromium and deletes its temporary profile.
 */
final class ChromeDevTools implements AutoCloseable {

    private static final ObjectMapper JSON = JsonMapper.builder().build();
    private static final Pattern LISTENING = Pattern.compile("DevTools listening on (ws://\\S+)");
    private static final int STDERR_TAIL = 2000;

    private final Process process;
    private final Path profile;
    private final Duration timeout;
    private final Instant deadline;
    private final StringBuffer stderr = new StringBuffer();
    private final Map<Integer, CompletableFuture<JsonNode>> pending = new ConcurrentHashMap<>();
    private final Map<String, List<BiConsumer<JsonNode, String>>> listeners = new ConcurrentHashMap<>();
    private final AtomicInteger nextId = new AtomicInteger(1);
    private final HttpClient client = HttpClient.newHttpClient();
    private volatile Throwable failure;
    private WebSocket socket;

    private ChromeDevTools(Process process, Path profile, Duration timeout) {
        this.process = process;
        this.profile = profile;
        this.timeout = timeout;
        this.deadline = Instant.now().plus(timeout);
    }

    /** Starts Chromium with the given flags, in a new profile, and connects to its DevTools. */
    static ChromeDevTools start(String chromePath, List<String> flags, Duration timeout)
            throws IOException, InterruptedException {
        Path profile = Files.createTempDirectory("markup-resume-chrome-");
        List<String> command = new ArrayList<>();
        command.add(chromePath);
        command.addAll(flags);
        command.add("--user-data-dir=" + profile);
        command.add("--remote-debugging-port=0");
        Process process;
        try {
            process = ChildEnvironment.restrict(new ProcessBuilder(command), profile)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
        } catch (IOException notStarted) {
            FileSystemUtils.deleteRecursively(profile);
            throw notStarted;
        }
        ChromeDevTools chrome = new ChromeDevTools(process, profile, timeout);
        try {
            chrome.connect();
        } catch (IOException | InterruptedException | RuntimeException failed) {
            chrome.close();
            throw failed;
        }
        return chrome;
    }

    /** Sends a command, to the browser or (with a sessionId) to an attached page, and waits for its result. */
    JsonNode call(String method, Map<String, ?> params, String sessionId) throws IOException, InterruptedException {
        return await(send(method, params, sessionId));
    }

    /** Sends a command without waiting; the result completes with the reply, or with what went wrong. */
    CompletableFuture<JsonNode> send(String method, Map<String, ?> params, String sessionId) {
        CompletableFuture<JsonNode> result = new CompletableFuture<>();
        if (failure != null) {
            result.completeExceptionally(failure);
            return result;
        }
        int id = nextId.getAndIncrement();
        Map<String, Object> message = new HashMap<>(Map.of("id", id, "method", method, "params", params));
        if (sessionId != null) {
            message.put("sessionId", sessionId);
        }
        pending.put(id, result);
        try {
            // The JDK's WebSocket refuses a send while the previous one is still going out.
            synchronized (this) {
                socket.sendText(JSON.writeValueAsString(message), true).join();
            }
        } catch (RuntimeException notSent) {
            pending.remove(id);
            result.completeExceptionally(notSent);
        }
        return result;
    }

    /** Calls the listener with the params and the sessionId of every event with this method. */
    void on(String method, BiConsumer<JsonNode, String> listener) {
        listeners
                .computeIfAbsent(method, ignored -> new CopyOnWriteArrayList<>())
                .add(listener);
    }

    /** Completes with the first event of this method in the given session. */
    CompletableFuture<JsonNode> once(String method, String sessionId) {
        CompletableFuture<JsonNode> event = new CompletableFuture<>();
        on(method, (params, eventSession) -> {
            if (sessionId.equals(eventSession)) {
                event.complete(params);
            }
        });
        return event;
    }

    /** Waits for the future until the shared deadline. */
    <T> T await(CompletableFuture<T> future) throws IOException, InterruptedException {
        long left = Duration.between(Instant.now(), deadline).toMillis();
        try {
            return future.get(Math.max(left, 0), TimeUnit.MILLISECONDS);
        } catch (TimeoutException late) {
            throw new IOException("Rendering took longer than " + timeout.toMillis() + " ms", late);
        } catch (ExecutionException failed) {
            throw new IOException(failed.getCause().getMessage(), failed.getCause());
        }
    }

    /**
     * Asks Chromium to quit, so it ends its own child processes, and kills whatever is left a moment later; then
     * deletes the profile.
     */
    @Override
    public void close() throws IOException, InterruptedException {
        try {
            if (socket != null && failure == null) {
                send("Browser.close", Map.of(), null);
            }
            process.waitFor(2, TimeUnit.SECONDS);
        } finally {
            if (socket != null) {
                socket.abort();
            }
            client.shutdownNow();
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            process.waitFor(5, TimeUnit.SECONDS);
            FileSystemUtils.deleteRecursively(profile);
        }
    }

    private void connect() throws IOException, InterruptedException {
        CompletableFuture<String> address = new CompletableFuture<>();
        Thread.ofVirtual().start(() -> readStderr(address));
        socket = await(client.newWebSocketBuilder().buildAsync(URI.create(await(address)), new Receiver()));
    }

    /**
     * Reads Chromium's stderr to the end, so a full pipe never blocks it: the DevTools address, and the last lines
     * for the error when it exits early.
     */
    private void readStderr(CompletableFuture<String> address) {
        try (BufferedReader lines =
                new BufferedReader(new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = lines.readLine()) != null) {
                stderr.append(line).append('\n');
                if (stderr.length() > STDERR_TAIL) {
                    stderr.delete(0, stderr.length() - STDERR_TAIL);
                }
                Matcher listening = LISTENING.matcher(line);
                if (listening.find()) {
                    address.complete(listening.group(1));
                }
            }
        } catch (IOException ignored) {
            // The stream closes when Chromium is killed.
        }
        address.completeExceptionally(new IOException(("Chrome exited. " + stderr).trim()));
    }

    private void dispatch(JsonNode message) {
        if (message.has("id")) {
            CompletableFuture<JsonNode> result =
                    pending.remove(message.get("id").asInt());
            if (result == null) {
                return;
            }
            if (message.has("error")) {
                result.completeExceptionally(new IOException(
                        "CDP " + message.path("error").path("message").asString()));
            } else {
                result.complete(message.path("result"));
            }
            return;
        }
        String sessionId = message.has("sessionId") ? message.get("sessionId").asString() : null;
        for (BiConsumer<JsonNode, String> listener :
                listeners.getOrDefault(message.path("method").asString(), List.of())) {
            listener.accept(message.path("params"), sessionId);
        }
    }

    private void fail(Throwable error) {
        if (failure == null) {
            failure = error;
        }
        pending.values().forEach(result -> result.completeExceptionally(failure));
        pending.clear();
    }

    /** Joins the frames of each message and dispatches it; a closed or broken socket fails what is pending. */
    private final class Receiver implements WebSocket.Listener {

        private final StringBuilder message = new StringBuilder();

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            message.append(data);
            if (last) {
                String text = message.toString();
                message.setLength(0);
                dispatch(JSON.readTree(text));
            }
            webSocket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            fail(new IOException(("Chrome closed DevTools. " + stderr).trim()));
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            fail(error);
        }
    }
}
