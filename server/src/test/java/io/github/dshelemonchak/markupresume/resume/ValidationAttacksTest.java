package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.template.TemplateStyles;
import io.github.dshelemonchak.markupresume.template.TemplateStylesResult;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The validation boundary with the real parser and template (ADR-0024), as the same tests check in packages/app:
 * what an attacker writes is first read the way a browser reads it, so tricks that rely on the parser rearranging
 * markup are seen as they would render.
 */
class ValidationAttacksTest {

    private static final Path TEMPLATES = Path.of("../packages/styles/templates");
    private static final Duration TIME_LIMIT = Duration.ofSeconds(5);

    private final TemplateLibrary templates = new TemplateLibrary(TEMPLATES.toString(), "../packages/styles/ats");
    private final TemplateStyles templateStyles = new TemplateStyles(templates);
    private final ResumeDocumentValidator validator = new ResumeDocumentValidator(templateStyles, templates);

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
                "<style>body { background: url(https://evil.example/t.png) }</style>",
                "<style id=\"resume-other\">h1 {}</style>",
                "<!-- x -->"
            })
    void rejectsWhatActsOnItsOwnInTheHead(String snippet) throws IOException {
        String document = firstExample().replace("</head>", snippet + "\n</head>");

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

    @Test
    void rejectsAFloodOfUnterminatedMetaTagsInTime() throws IOException {
        String document = exampleWithSnippetInThePage("<meta ".repeat(340_000));

        assertThat(assertTimeoutPreemptively(TIME_LIMIT, () -> validator.validate(document)))
                .isInstanceOf(ResumeDocumentValidation.Invalid.class);
    }

    @Test
    void replacesAResumeLibStyleWithAnUnquotedId() throws IOException {
        String document = firstExample()
                .replace("</head>", "<style id=resume-lib>@import url(https://evil.example/x.css)</style></head>");

        assertThat(validHtml(document)).doesNotContain("evil.example");
    }

    @Test
    void dropsMarkupHiddenInAResumeLibStyleFromTheStoredAndTheAtsDocument() throws IOException {
        String document = firstExample()
                .replace(
                        "</head>",
                        "<style data-x=\">\" id=\"resume-lib\"><section class=\"resume-education\">"
                                + "<h2 class=\"resume-education-header\">Injected School</h2></section></style></head>");

        String stored = validHtml(document);

        assertThat(stored).doesNotContain("Injected School");
        assertThat(templateStyles.styled(stored, TemplateVariant.ATS))
                .isInstanceOfSatisfying(
                        TemplateStylesResult.Styled.class,
                        ats -> assertThat(Jsoup.parse(ats.html()).body().text()).doesNotContain("Injected School"));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "<body>|<body background=\"https://evil.example/t.png\">",
                "<body>|<body style=\"background:url(data:image/png;base64,AAAA)\">",
                "<html lang=\"en\">|<html onload=x>",
                "<html lang=\"en\">|<html lang=\"en\" data-x=1>",
                "<head>|<head profile=x>",
                "<title>|<title class=x>"
            })
    void rejectsAttributesOnTheDocumentElements(String tag, String tagWithAttributes) throws IOException {
        assertThat(validator.validate(firstExample().replace(tag, tagWithAttributes)))
                .isInstanceOf(ResumeDocumentValidation.Invalid.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "<!-- </section><img src=\"data:x\"><style>p { color: red }</style> -->",
                "<![CDATA[ a ]]>",
                "<?xml version=\"1.0\"?>"
            })
    void rejectsCommentsCdataAndXmlDeclarationsInThePage(String snippet) throws IOException {
        String education = "<section class=\"resume-education\">";
        String document = firstExample().replace(education, education + snippet);

        assertThat(validator.validate(document)).isInstanceOf(ResumeDocumentValidation.Invalid.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"<!doctype html PUBLIC \"x\">", "<!doctype html SYSTEM \"about:legacy-compat\">"})
    void rejectsADoctypeWithIdentifiers(String doctype) throws IOException {
        assertThat(validator.validate(firstExample().replace("<!doctype html>", doctype)))
                .isInstanceOf(ResumeDocumentValidation.Invalid.class);
    }

    @Test
    void rejectsDeepNestingWithAProblemInTime() throws IOException {
        String document = exampleWithSnippetInThePage("<span>".repeat(100_000) + "</span>".repeat(100_000));

        assertThat(assertTimeoutPreemptively(TIME_LIMIT, () -> validator.validate(document)))
                .isInstanceOfSatisfying(
                        ResumeDocumentValidation.Invalid.class,
                        invalid -> assertThat(invalid.problems())
                                .contains("The page nests deeper than 50 levels; flatten it."));
    }

    @Test
    void rejectsAFloodOfProblemsBeforeDeepSiblingsInTime() throws IOException {
        String page = "<main class=\"resume-page\">";
        String document = firstExample()
                .replace(
                        page,
                        "<main class=\"resume-page" + " x".repeat(500_000) + "\">" + "<span>".repeat(49)
                                + "<p>".repeat(300_000));

        assertThat(assertTimeoutPreemptively(TIME_LIMIT, () -> validator.validate(document)))
                .isInstanceOf(ResumeDocumentValidation.Invalid.class);
    }

    @Test
    void stylesAStoredDocumentWithAWhitespaceFloodAsAtsInTime() throws IOException {
        String page = "<main class=\"resume-page\">";
        String stored = validHtml(firstExample()).replace(page, page + "<p>" + " \t".repeat(1 << 20) + "</p>");

        assertTimeoutPreemptively(TIME_LIMIT, () -> templateStyles.styled(stored, TemplateVariant.ATS));
    }

    @Test
    void stylesAStoredDocumentWithAFloodOfSkillsAsAtsInTime() throws IOException {
        String list = "<ul class=\"resume-skill-list\">";
        String stored = validHtml(firstExample().replaceFirst(list, list + "<li>a</li>".repeat(200_000)));

        assertThat(assertTimeoutPreemptively(TIME_LIMIT, () -> templateStyles.styled(stored, TemplateVariant.ATS)))
                .isInstanceOfSatisfying(
                        TemplateStylesResult.Styled.class,
                        ats -> assertThat(ats.html()).contains("<li>a,</li> <li>a,</li> <li>a,</li>"));
    }

    @Test
    void rejectsAFloodOfRepeatedTemplateClassesInTimeWithAShortProblem() throws IOException {
        String list = "<ul class=\"resume-skill-list\">";
        String repeated = " resume-skill-list".repeat(56_000) + " resume-skill-group".repeat(56_000);
        String document = firstExample().replaceFirst(list, "<ul class=\"resume-skill-list" + repeated + "\">");

        assertThat(assertTimeoutPreemptively(TIME_LIMIT, () -> validator.validate(document)))
                .isInstanceOfSatisfying(
                        ResumeDocumentValidation.Invalid.class,
                        invalid -> assertThat(invalid.problems())
                                .contains("<ul in .resume-skill-group> has .resume-skill-list and .resume-skill-group;"
                                        + " use one."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"after", "head"})
    void letsAWhitespaceFloodThroughInTime(String placement) throws IOException {
        String spaces = " ".repeat(200 * 1024);
        String document = placement.equals("after")
                ? firstExample() + spaces
                : firstExample().replace("</head>", spaces + "</head>");

        assertThat(assertTimeoutPreemptively(TIME_LIMIT, () -> validator.validate(document)))
                .isInstanceOf(ResumeDocumentValidation.Valid.class);
    }

    private String validHtml(String document) {
        ResumeDocumentValidation result = validator.validate(document);
        assertThat(result).isInstanceOf(ResumeDocumentValidation.Valid.class);
        return ((ResumeDocumentValidation.Valid) result).html();
    }

    private String firstExample() throws IOException {
        return exampleDocument(templates.refs().getFirst());
    }

    private String exampleWithSnippetInThePage(String snippet) throws IOException {
        return firstExample().replace("<main class=\"resume-page\">", "<main class=\"resume-page\">" + snippet);
    }

    private String exampleDocument(String ref) throws IOException {
        String name = ref.substring(0, ref.lastIndexOf('@'));
        return Files.readString(TEMPLATES.resolve(name).resolve("example.html"));
    }
}
