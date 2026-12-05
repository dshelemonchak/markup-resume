package io.github.dshelemonchak.markupresume.pdf;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Renders a CV's document into a PDF in headless Chromium, one browser per export (ADR-0008), as the Node app's
 * chrome-pdf-renderer does. It opens the CV at an address on this server and answers that request itself with the
 * document it was given (ADR-0027), so the template's fonts and icons load from the API like in the viewer. It lets
 * no other request out, turns the page's scripts off, snapshots the text and links, and prints with the page size
 * the CSS declares.
 */
@Component
public class ChromePdfRenderer {

    private static final Logger log = LoggerFactory.getLogger(ChromePdfRenderer.class);

    private static final ObjectMapper JSON = JsonMapper.builder().build();
    private static final Duration RENDER_TIMEOUT = Duration.ofSeconds(30);

    private static final List<String> FLAGS = List.of(
            "--headless",
            // The container runs Chromium as a normal user without the kernel features its sandbox needs.
            "--no-sandbox",
            "--disable-gpu",
            "--no-first-run",
            "--no-default-browser-check");

    /**
     * Runs in the page (through CDP, while the page's own scripts are off): what the PDF should contain. Text blocks
     * are the innermost of the selector's elements, in document order.
     */
    private static final String SNAPSHOT = """
            (async () => {
              await document.fonts.ready;
              const selector = "h1, h2, h3, h4, h5, h6, p, li, dt, dd";
              const blocks = [...document.querySelectorAll(selector)]
                .filter((element) => !element.querySelector(selector))
                .map((element) => element.innerText.replace(/\\s+/g, ' ').trim())
                .filter(Boolean);
              const links = [...document.querySelectorAll('a[href]')].map((a) => ({ href: a.href, text: a.innerText.trim() }));
              return { title: document.title, blocks, links };
            })()""";

    private final String chromePath;
    private final String appUrl;

    ChromePdfRenderer(@Value("${markup.pdf.chrome-path:}") String chromePath, @Value("${server.port:8080}") int port) {
        this.chromePath = chromePath;
        this.appUrl = "http://127.0.0.1:" + port;
    }

    /** Whether there is a Chromium to print with (CHROME_PATH, set in the image). */
    public boolean isAvailable() {
        return !chromePath.isBlank();
    }

    /** The document printed to PDF, and what its page showed, to check the PDF against. */
    public RenderedResume render(String html) throws IOException, InterruptedException {
        String api = appUrl + "/api/v1/";
        // Never reaches the server: the renderer answers it. Being on the server's origin, /api/v1 URLs resolve.
        String documentUrl = appUrl + "/render/document";
        try (ChromeDevTools chrome = ChromeDevTools.start(chromePath, FLAGS, RENDER_TIMEOUT)) {
            String targetId = chrome.call("Target.createTarget", Map.of("url", "about:blank"), null)
                    .path("targetId")
                    .asString();
            String sessionId = chrome.call("Target.attachToTarget", Map.of("targetId", targetId, "flatten", true), null)
                    .path("sessionId")
                    .asString();

            // Every request pauses here: the document is answered from memory, this server's API goes on (fonts and
            // icons), anything else is refused. A request the page cancelled fails its reply, which nobody awaits.
            chrome.on("Fetch.requestPaused", (params, eventSession) -> {
                if (!sessionId.equals(eventSession)) {
                    return;
                }
                String requestId = params.path("requestId").asString();
                String url = params.path("request").path("url").asString();
                if (url.equals(documentUrl)) {
                    chrome.send(
                            "Fetch.fulfillRequest",
                            Map.of(
                                    "requestId",
                                    requestId,
                                    "responseCode",
                                    200,
                                    "responseHeaders",
                                    List.of(Map.of("name", "Content-Type", "value", "text/html; charset=utf-8")),
                                    "body",
                                    Base64.getEncoder().encodeToString(html.getBytes(StandardCharsets.UTF_8))),
                            sessionId);
                } else if (url.startsWith(api)) {
                    chrome.send("Fetch.continueRequest", Map.of("requestId", requestId), sessionId);
                } else {
                    // A template that loads anything from elsewhere shows up here: in the PDF it is missing. The
                    // favicon is Chromium's own request, on every export.
                    if (!url.equals(appUrl + "/favicon.ico")) {
                        log.warn("Blocked a request of the document to {}", url);
                    }
                    chrome.send(
                            "Fetch.failRequest",
                            Map.of("requestId", requestId, "errorReason", "BlockedByClient"),
                            sessionId);
                }
            });
            chrome.call("Fetch.enable", Map.of("patterns", List.of(Map.of("urlPattern", "*"))), sessionId);
            chrome.call("Emulation.setScriptExecutionDisabled", Map.of("value", true), sessionId);
            chrome.call("Page.enable", Map.of(), sessionId);

            CompletableFuture<JsonNode> loaded = chrome.once("Page.loadEventFired", sessionId);
            JsonNode navigated = chrome.call("Page.navigate", Map.of("url", documentUrl), sessionId);
            if (navigated.has("errorText")) {
                throw new IOException("Chrome could not open " + documentUrl + ": "
                        + navigated.get("errorText").asString());
            }
            chrome.await(loaded);

            JsonNode evaluated = chrome.call(
                    "Runtime.evaluate",
                    Map.of("expression", SNAPSHOT, "awaitPromise", true, "returnByValue", true),
                    sessionId);
            if (evaluated.has("exceptionDetails")) {
                throw new IOException("Page snapshot failed: "
                        + evaluated.path("exceptionDetails").path("text").asString());
            }
            PageSnapshot page = JSON.treeToValue(evaluated.path("result").path("value"), PageSnapshot.class);

            String pdf = chrome.call(
                            "Page.printToPDF",
                            Map.of("printBackground", true, "preferCSSPageSize", true, "displayHeaderFooter", false),
                            sessionId)
                    .path("data")
                    .asString();
            return new RenderedResume(Base64.getDecoder().decode(pdf), page);
        }
    }

    public record RenderedResume(byte[] pdf, PageSnapshot page) {}
}
