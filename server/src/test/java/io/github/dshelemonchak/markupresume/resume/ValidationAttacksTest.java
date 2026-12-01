package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.template.TemplateStyles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The validation boundary with the real parser and template (ADR-0024), as the same tests check in packages/app:
 * what an attacker writes is first read the way a browser reads it, so tricks that rely on the parser rearranging
 * markup are seen as they would render.
 */
class ValidationAttacksTest {

    private static final Path TEMPLATES = Path.of("../packages/styles/templates");

    private final TemplateLibrary templates = new TemplateLibrary(TEMPLATES.toString(), "../packages/styles/ats");
    private final ResumeDocumentValidator validator =
            new ResumeDocumentValidator(new TemplateStyles(templates), templates);

    /** Every template's own example must pass its own schema, as the same test checks in packages/app. */
    @Test
    void letsEveryTemplateExampleThroughAsCanonicalHtmlThatIsStable() throws IOException {
        for (String ref : templates.refs()) {
            ResumeDocumentValidation result = validator.validate(exampleDocument(ref));

            assertThat(result).as(ref).isInstanceOf(ResumeDocumentValidation.Valid.class);
            ResumeDocumentValidation.Valid valid = (ResumeDocumentValidation.Valid) result;
            assertThat(validator.validate(valid.html())).as(ref).isEqualTo(valid);
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "<meta http-equiv=\"refresh\" content=\"0;url=https://evil.example\">",
                "<base href=\"https://evil.example/\">",
                "<link rel=\"stylesheet\" href=\"https://evil.example/x.css\">",
                "<script>alert(1)</script>",
                "<style>body { background: url(https://evil.example/t.png) }</style>"
            })
    void rejectsWhatActsOnItsOwnInTheHead(String snippet) throws IOException {
        String document = exampleDocument(templates.refs().getFirst()).replace("</head>", snippet + "\n</head>");

        assertThat(validator.validate(document)).isInstanceOf(ResumeDocumentValidation.Invalid.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "<script>alert(1)</script>",
                "<scr<script>ipt>alert(1)</script>",
                "<p onclick=\"alert(1)\">x</p>",
                "<p OnClIcK=\"alert(1)\">x</p>",
                "<a href=\"JaVaScRiPt:alert(1)\">x</a>",
                "<a href=\"&#106;avascript:alert(1)\">x</a>",
                "<a href=\"data:text/html,&lt;script&gt;alert(1)&lt;/script&gt;\">x</a>",
                "<iframe src=\"https://evil.example\"></iframe>",
                "<iframe srcdoc=\"<script>alert(1)</script>\"></iframe>",
                "<form action=\"https://evil.example\"><input name=\"password\"></form>",
                "<svg><script>alert(1)</script></svg>",
                "<img src=\"x\" onerror=\"alert(1)\">",
                "<p style=\"background: url(https://evil.example/t.png)\">x</p>",
                "<meta http-equiv=\"refresh\" content=\"0;url=https://evil.example\">"
            })
    void rejectsWhatActsOnItsOwnInThePage(String snippet) throws IOException {
        assertThat(validator.validate(exampleWithSnippetInThePage(snippet)))
                .isInstanceOf(ResumeDocumentValidation.Invalid.class);
    }

    @Test
    void seesABlockTheBrowserPushesOutOfAParagraphAsItRenders() throws IOException {
        // The browser closes the <p> before the <div>, so the div lands in the page, where it does not belong.
        assertThat(validator.validate(exampleWithSnippetInThePage("<p>Text<div>Block</div></p>")))
                .isInstanceOf(ResumeDocumentValidation.Invalid.class);
    }

    private String exampleWithSnippetInThePage(String snippet) throws IOException {
        return exampleDocument(templates.refs().getFirst())
                .replace("<main class=\"resume-page\">", "<main class=\"resume-page\">" + snippet);
    }

    private String exampleDocument(String ref) throws IOException {
        String name = ref.substring(0, ref.lastIndexOf('@'));
        return Files.readString(TEMPLATES.resolve(name).resolve("example.html"));
    }
}
