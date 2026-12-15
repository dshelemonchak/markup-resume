package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.template.MarkupSchema;
import io.github.dshelemonchak.markupresume.template.MarkupSchema.ClassRule;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

/** The same documents as checkMarkup in packages/app, on the tree jsoup builds from them. */
class MarkupCheckTest {

    private static final MarkupSchema SCHEMA =
            new MarkupSchema(List.of("p", "ul", "li", "a", "strong"), schemaClasses());

    private static final String HEADER = "<h2 class=\"resume-skills-header\"></h2>";

    @Test
    void acceptsAPageBuiltByTheSchema() {
        String html = documentWith("""
                <meta charset="utf-8">
                <meta name="resume:title" content="Senior engineer">
                <title></title>
                <style id="resume-lib"></style>
                """, """
                <section class="resume-skills">
                  %s
                  <p><strong></strong><a href="https://x"></a></p>
                </section>
                <section class="resume-skills">
                  %s
                  <li class="resume-contact resume-contact-email"></li>
                </section>
                """.formatted(HEADER, HEADER));

        assertThat(problemsIn(html)).isEmpty();
    }

    @Test
    void namesUnknownClassesWrongTagsAndWrongParents() {
        String html = documentWith("", """
                <section class="resume-skills">
                  <p class="resume-skills-header"></p>
                  <p class="resume-skill-title"></p>
                </section>
                <h2 class="resume-skills-header"></h2>
                """);

        assertThat(problemsIn(html))
                .containsExactly(
                        ".resume-skills-header goes on <h2>, not on <p>.",
                        "Unknown class \"resume-skill-title\" on <p in .resume-skills>; "
                                + "use only the classes from read_template.",
                        ".resume-skills-header is inside .resume-page; it belongs in .resume-skills.");
    }

    @Test
    void needsExactlyOneKindClassWhereTheSchemaAsksForOne() {
        String html = documentWith("", """
                <section class="resume-skills">
                  %s
                  <li class="resume-contact"></li>
                  <li class="resume-contact resume-contact-email resume-contact-phone"></li>
                </section>
                """.formatted(HEADER));

        String problem = ".resume-contact in .resume-skills needs exactly one kind class: "
                + "resume-contact-email, resume-contact-phone.";
        assertThat(problemsIn(html)).containsExactly(problem, problem);
    }

    @Test
    void countsARepeatedClassOnce() {
        String html = documentWith("", """
                <section class="resume-skills resume-skills">
                  %s
                  <li class="resume-contact resume-contact-email resume-contact-email"></li>
                </section>
                <section class="resume-skills resume-contact resume-skills resume-contact"></section>
                """.formatted(HEADER));

        assertThat(problemsIn(html))
                .contains("<section in .resume-page> has .resume-skills and .resume-contact; use one.")
                .noneMatch(problem -> problem.contains("kind class"));
    }

    @Test
    void keepsOutScriptsImagesOtherStylesInlineStylesHandlersAndOddLinks() {
        String html = documentWith("""
                <style></style>
                <script></script>
                """, """
                <section class="resume-skills">
                  %s
                  <img>
                  <script></script>
                  <p style="color: red" onclick="x()"></p>
                  <a href="javascript:alert(1)"></a>
                </section>
                """.formatted(HEADER));

        assertThat(problemsIn(html))
                .containsExactly(
                        "<style> is not allowed: the template does all the styling "
                                + "(Markup Résumé adds <style id=\"resume-lib\">).",
                        "<script> is not allowed in <head>.",
                        "<img in .resume-skills> is not allowed.",
                        "<script in .resume-skills> is not allowed.",
                        "The style attribute on <p in .resume-skills> is not allowed: the template does the styling.",
                        "The onclick attribute on <p in .resume-skills> is not allowed.",
                        "The link \"javascript:alert(1)\" in .resume-skills must start with https://, mailto: or tel:.");
    }

    @Test
    void keepsOutEveryOtherWayToLoadEmbedSubmitOrRunSomething() {
        for (String inHead :
                List.of("<base>", "<link>", "<iframe></iframe>", "<noscript></noscript>", "<template></template>")) {
            String html = documentWith(inHead, "<section class=\"resume-skills\">" + HEADER + "</section>");
            assertThat(problemsIn(html)).as(inHead).isNotEmpty();
        }

        List<String> inPage = List.of(
                "<form></form>",
                "<input>",
                "<button></button>",
                "<iframe></iframe>",
                "<object></object>",
                "<embed>",
                "<svg></svg>",
                "<math></math>",
                "<video></video>",
                "<style></style>",
                "<p srcdoc=\"&lt;script&gt;x()&lt;/script&gt;\"></p>",
                "<p onmouseover=\"x()\"></p>",
                "<p id=\"x\"></p>");
        for (String element : inPage) {
            String html = documentWith("", "<section class=\"resume-skills\">" + HEADER + element + "</section>");
            assertThat(problemsIn(html)).as(element).isNotEmpty();
        }
    }

    @Test
    void letsLinksGoOnlyToHttpsHttpMailtoAndTel() {
        for (String href :
                List.of("https://example.com", "http://example.com", "mailto:a@example.com", "tel:+351000")) {
            assertThat(problemsIn(documentWithLink(href))).as(href).isEmpty();
        }
        for (String href : List.of(
                "JaVaScRiPt:alert(1)",
                "  javascript:alert(1)",
                "vbscript:msgbox(1)",
                "data:text/html,x",
                "//evil.example",
                "/relative",
                "file:///etc/passwd")) {
            assertThat(problemsIn(documentWithLink(href))).as(href).isNotEmpty();
        }
    }

    @Test
    void letsMetaCarryOnlyCharsetOrNameAndContentWithAKnownName() {
        String allowed = """
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width">
                <meta name="author" content="Alex Morgan">
                <meta name="resume:template" content="classic@0.0.3">
                """;
        assertThat(problemsIn(documentWith(allowed, skillsSection()))).isEmpty();

        for (String meta : List.of(
                "<meta http-equiv=\"refresh\" content=\"0;url=https://evil.example\">",
                "<meta name=\"referrer\" content=\"no-referrer\">",
                "<meta name=\"author\" content=\"X\" property=\"og:title\">",
                "<meta charset=\"utf-8\" name=\"author\">",
                "<meta name=\"author\">",
                "<meta>")) {
            assertThat(problemsIn(documentWith(meta, skillsSection())))
                    .as(meta)
                    .containsExactly("<meta> may only carry charset, or name and content with a name of "
                            + "resume:title, resume:template, viewport, author.");
        }
    }

    @Test
    void wantsTheWholeBodyInsideOnePageElement() {
        String html =
                "<!doctype html><html><head></head><body><main class=\"resume-page\"></main><p></p></body></html>";

        assertThat(problemsIn(html))
                .containsExactly(
                        "<body> must hold exactly one element: the page, <main class=\"resume-page\">.",
                        "<p> is outside the page; everything goes inside <main class=\"resume-page\">.");
    }

    @Test
    void wantsASectionToOpenWithItsHeading() {
        String html = documentWith("", "<section class=\"resume-skills\"><p></p>" + HEADER + "</section>");

        assertThat(problemsIn(html))
                .containsExactly(".resume-skills must start with its heading, <h2 class=\"resume-skills-header\">.");
    }

    @Test
    void asksForAClassOnATagTheTemplateUsesOnlyWithOne() {
        String html = documentWith("", "<section class=\"resume-skills\">" + HEADER + "<h2></h2></section>");

        assertThat(problemsIn(html)).containsExactly("<h2 in .resume-skills> needs a class from the template.");
    }

    @Test
    void stopsAfterTwentyProblems() {
        String html = documentWith("", "<p class=\"x\"></p>".repeat(30));

        List<String> problems = problemsIn(html);

        assertThat(problems).hasSize(21).last().isEqualTo("…and more problems.");
    }

    private static List<String> problemsIn(String html) {
        return MarkupCheck.problemsAgainstSchema(Jsoup.parse(html), SCHEMA);
    }

    private static String documentWithLink(String href) {
        return documentWith(
                "", "<section class=\"resume-skills\">" + HEADER + "<a href=\"" + href + "\"></a></section>");
    }

    private static String skillsSection() {
        return "<section class=\"resume-skills\">" + HEADER + "</section>";
    }

    private static String documentWith(String head, String page) {
        return "<!doctype html><html><head>" + head + "</head><body><main class=\"resume-page\">" + page
                + "</main></body></html>";
    }

    private static Map<String, ClassRule> schemaClasses() {
        Map<String, ClassRule> classes = new LinkedHashMap<>();
        classes.put("resume-page", new ClassRule(List.of("main"), List.of(), null, null));
        classes.put(
                "resume-skills",
                new ClassRule(List.of("section"), List.of("resume-page"), "resume-skills-header", null));
        classes.put("resume-skills-header", new ClassRule(List.of("h2"), List.of("resume-skills"), null, null));
        classes.put(
                "resume-contact",
                new ClassRule(
                        List.of("li"),
                        List.of("resume-skills"),
                        null,
                        List.of("resume-contact-email", "resume-contact-phone")));
        return classes;
    }
}
