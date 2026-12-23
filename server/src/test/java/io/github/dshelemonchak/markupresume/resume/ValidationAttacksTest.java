package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The validation boundary and the renderer with the real templates (ADR-0024, ADR-0031): what an attacker can put
 * into a CV's content is either rejected or rendered as text.
 */
class ValidationAttacksTest {

    private static final Path TEMPLATES = Path.of("../packages/styles/templates");
    private static final Duration TIME_LIMIT = Duration.ofSeconds(5);

    private final TemplateLibrary templates = new TemplateLibrary(TEMPLATES.toString(), "../packages/styles/ats");
    private final ResumeDocumentValidator validator = new ResumeDocumentValidator(templates);
    private final ResumeRenderer renderer = new ResumeRenderer(templates, TEMPLATES.toString());

    @Test
    void letsEveryTemplateExampleThroughAsCanonicalJsonThatIsStable() throws IOException {
        for (String name : templates.names()) {
            ResumeDocumentValidation result = validator.validate(exampleContent(name));

            assertThat(result).as(name).isInstanceOf(ResumeDocumentValidation.Valid.class);
            ResumeDocumentValidation.Valid valid = (ResumeDocumentValidation.Valid) result;
            assertThat(validator.validate(valid.json())).as(name).isEqualTo(valid);
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "javascript:alert(1)",
                "JaVaScRiPt:alert(1)",
                " javascript:alert(1)",
                "\\u0001javascript:alert(1)",
                "&#106;avascript:alert(1)",
                "data:text/html,<script>alert(1)</script>",
                "vbscript:msgbox(1)",
                "//evil.example/x"
            })
    void rejectsALinkThatActsOnItsOwn(String href) throws IOException {
        String content = firstExample()
                .replace(
                        "\"href\": \"https://github.com/example\"", "\"href\": \"" + href.replace("\"", "\\\"") + "\"");

        assertThat(validator.validate(content)).isInstanceOf(ResumeDocumentValidation.Invalid.class);
    }

    @Test
    void rendersMarkupInTheTextAsText() throws IOException {
        String content = firstExample()
                .replace(
                        "\"name\": \"Alex Morgan\"",
                        "\"name\": \"<script>alert(1)</script><img src=x onerror=alert(1)>\"");

        String html = renderedVisual(content);

        Document page = Jsoup.parse(html);
        assertThat(page.select("script, img")).isEmpty();
        assertThat(page.selectFirst("h1.resume-name").text())
                .isEqualTo("<script>alert(1)</script><img src=x onerror=alert(1)>");
    }

    @Test
    void keepsAStyleEndTagInTheTitleOutOfTheStyles() throws IOException {
        String content = firstExample()
                .replaceFirst("\"title\": \"[^\"]*\"", "\"title\": \"</title><style>body{display:none}</style>\"");

        Document page = Jsoup.parse(renderedVisual(content));

        assertThat(page.select("style")).hasSize(1);
        assertThat(page.title()).isEqualTo("</title><style>body{display:none}</style>");
    }

    @Test
    void rejectsDeepNestingInTime() throws IOException {
        String content = firstExample()
                .replace(
                        "\"sections\": [", "\"x\": " + "[".repeat(100_000) + "]".repeat(100_000) + ", \"sections\": [");

        assertThat(assertTimeoutPreemptively(TIME_LIMIT, () -> validator.validate(content)))
                .isInstanceOf(ResumeDocumentValidation.Invalid.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"after", "inside"})
    void letsAWhitespaceFloodThroughInTime(String placement) throws IOException {
        String spaces = " ".repeat(200 * 1024);
        String content = placement.equals("after")
                ? firstExample() + spaces
                : firstExample().replaceFirst("\\{", "{" + spaces);

        assertThat(assertTimeoutPreemptively(TIME_LIMIT, () -> validator.validate(content)))
                .isInstanceOf(ResumeDocumentValidation.Valid.class);
    }

    @Test
    void rendersAFloodOfSkillsAsAtsInTime() throws IOException {
        String content = firstExample().replaceFirst("\"skills\": \\[", "\"skills\": [" + "\"a\", ".repeat(20_000));
        ResumeDocumentValidation.Valid valid = (ResumeDocumentValidation.Valid) validator.validate(content);

        String ats = assertTimeoutPreemptively(
                TIME_LIMIT,
                () -> renderer.render(valid.content(), TemplateVariant.ATS).html());

        assertThat(ats).contains(",</li>");
    }

    @Test
    void printsADraftsActiveLinksAsPlainTextAndItsMarkupAsText() throws IOException {
        String markup = "<script>alert(1)</script><img src=x onerror=alert(1)>";
        for (String name : templates.names()) {
            String draft = exampleContent(name)
                    .replaceAll("\"href\": \"[^\"]*\"", "\"href\": \"javascript:alert(1)\"")
                    .replace("\"name\": \"Alex Morgan\"", "\"name\": \"" + markup + "\"");
            ResumeDraftCheck.Renderable renderable = (ResumeDraftCheck.Renderable) validator.checkDraft(draft);

            for (TemplateVariant variant : TemplateVariant.values()) {
                String html = renderer.render(renderable.content(), variant).html();

                Document page = Jsoup.parse(html);
                assertThat(html).as(name).doesNotContain("javascript:");
                assertThat(page.select("script, img, a[href]")).as(name).isEmpty();
                assertThat(page.selectFirst("h1.resume-name").text()).as(name).isEqualTo(markup);
            }
        }
    }

    private String renderedVisual(String content) {
        ResumeDocumentValidation result = validator.validate(content);
        assertThat(result).isInstanceOf(ResumeDocumentValidation.Valid.class);
        return renderer.render(((ResumeDocumentValidation.Valid) result).content(), TemplateVariant.VISUAL)
                .html();
    }

    private String firstExample() throws IOException {
        return exampleContent(templates.names().getFirst());
    }

    private static String exampleContent(String name) throws IOException {
        return Files.readString(TEMPLATES.resolve(name).resolve("example.json"));
    }
}
