package io.github.dshelemonchak.markupresume.oauth;

import static org.springframework.web.util.HtmlUtils.htmlEscape;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** The pages of the authorization server a browser sees, with the Node app's text and headers. */
final class OAuthPages {

    private static final MediaType HTML = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);

    private OAuthPages() {}

    static ResponseEntity<String> consent(
            String clientName, String userName, String redirectUri, String clientId, String state) {
        String name = htmlEscape(clientName);
        String body = """
                <h1>Connect %s?</h1>
                <p><strong>%s</strong> wants to read and edit your CVs in Markup Résumé%s.</p>
                <p class="note">Allowing sends you back to <code>%s</code>.</p>
                <form method="post" action="/oauth/authorize">
                  <input type="hidden" name="client_id" value="%s" />
                  <input type="hidden" name="state" value="%s" />
                  <button type="submit" name="scope" value="%s" class="primary">Allow</button>
                  <button type="submit" name="decision" value="deny">Deny</button>
                </form>""".formatted(
                        name,
                        name,
                        userName != null ? " as " + htmlEscape(userName) : "",
                        htmlEscape(URI.create(redirectUri).getRawAuthority()),
                        htmlEscape(clientId),
                        htmlEscape(state),
                        ClientRegistrations.SCOPE);
        return ResponseEntity.ok()
                .headers(headers(redirectUri))
                .contentType(HTML)
                .body(page("Connect to Markup Résumé", body));
    }

    static ResponseEntity<String> error(String message) {
        return ResponseEntity.badRequest()
                .headers(headers(null))
                .contentType(HTML)
                .body(errorPage(message));
    }

    static void sendError(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        headers(null).forEach((name, values) -> response.setHeader(name, values.getFirst()));
        response.setContentType(HTML.toString());
        response.getWriter().write(errorPage(message));
    }

    /**
     * Never framed (clickjacking), never cached. The consent form posts here, and the answer redirects to the client:
     * browsers apply form-action to that redirect too, so the client's origin is allowed as well. Not no-referrer:
     * with it, browsers send Origin: null on the form's POST, which the Origin check refuses.
     */
    private static HttpHeaders headers(String formTarget) {
        String formAction = formTarget != null ? "'self' " + origin(formTarget) : "'none'";
        HttpHeaders headers = new HttpHeaders();
        headers.set(
                "Content-Security-Policy",
                "default-src 'none'; style-src 'unsafe-inline'; form-action " + formAction
                        + "; frame-ancestors 'none'");
        headers.set("X-Frame-Options", "DENY");
        headers.set(HttpHeaders.CACHE_CONTROL, "no-store");
        headers.set("Referrer-Policy", "same-origin");
        return headers;
    }

    private static String origin(String uri) {
        URI parsed = URI.create(uri);
        return parsed.getScheme() + "://" + parsed.getRawAuthority();
    }

    private static String errorPage(String message) {
        return page("Cannot connect", "<h1>Cannot connect</h1>\n<p>" + htmlEscape(message) + "</p>");
    }

    private static String page(String title, String body) {
        return """
                <!doctype html>
                <html lang="en">
                  <head>
                    <meta charset="utf-8" />
                    <meta name="viewport" content="width=device-width, initial-scale=1" />
                    <title>%s</title>
                    <style>
                      body { font: 15px/1.5 system-ui, sans-serif; max-width: 30rem; margin: 15vh auto; padding: 0 1rem; color: #222; }
                      .note { color: #666; font-size: 13px; }
                      button { font: inherit; padding: 0.4rem 1rem; margin-right: 0.5rem; border-radius: 6px; border: 1px solid #ccc; background: #fff; cursor: pointer; }
                      button.primary { background: #0d6efd; border-color: #0d6efd; color: #fff; }
                    </style>
                  </head>
                  <body>
                %s
                  </body>
                </html>
                """.formatted(title, body);
    }
}
