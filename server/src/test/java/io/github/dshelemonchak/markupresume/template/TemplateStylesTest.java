package io.github.dshelemonchak.markupresume.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** The same documents as withTemplateStyles in packages/app. */
class TemplateStylesTest {

    private static final String REF = "classic@0.0.3";
    private static final String TEMPLATE_META = "    <meta name=\"resume:template\" content=\"" + REF + "\" />\n";

    /** A library with one template, whose CSS is the same for both versions. */
    private final TemplateStyles templateStyles =
            stylesOf((ref, variant) -> ref.equals(REF) ? Optional.of("body { color: red; }") : Optional.empty());

    @Test
    void insertsTheTemplateCssAtTheEndOfTheHead() {
        TemplateStylesResult styled = templateStyles.styled(doc(TEMPLATE_META), TemplateVariant.VISUAL);

        assertThat(styled)
                .isEqualTo(new TemplateStylesResult.Styled(doc(TEMPLATE_META
                        + "    <style id=\"resume-lib\" data-resume-lib=\"" + REF + "\">\n"
                        + "body { color: red; }\n    </style>\n")));
    }

    @Test
    void replacesWhateverTheSenderPutIntoResumeLib() {
        String sent = doc(TEMPLATE_META + "    <style id=\"resume-lib\">h1 { color: blue; }</style>\n");

        String once = html(templateStyles.styled(sent, TemplateVariant.VISUAL));

        assertThat(once).doesNotContain("color: blue");
        assertThat(html(templateStyles.styled(once, TemplateVariant.VISUAL))).isEqualTo(once);
    }

    @Test
    void leavesADocumentWithoutATemplateAsItIs() {
        String html = doc("    <style id=\"resume-lib\">h1 {}</style>\n");

        assertThat(templateStyles.styled(html, TemplateVariant.VISUAL))
                .isEqualTo(new TemplateStylesResult.Styled(html));
    }

    @Test
    void namesTheKnownTemplatesWhenTheReferenceIsUnknown() {
        String html = doc("    <meta name=\"resume:template\" content=\"modern@3\" />\n");

        assertThat(templateStyles.styled(html, TemplateVariant.VISUAL))
                .isEqualTo(new TemplateStylesResult.Problem(
                        "Unknown template \"modern@3\" in resume:template; use one of: \"classic@0.0.3\"."));
    }

    @Test
    void needsAHeadToPutTheStylesIn() {
        String html = "<!doctype html><meta name=\"resume:template\" content=\"" + REF + "\"><p>no head</p></html>";

        assertThat(templateStyles.styled(html, TemplateVariant.VISUAL))
                .isInstanceOf(TemplateStylesResult.Problem.class);
    }

    @Test
    void insertsTheAtsStylesForTheAtsVersion() {
        TemplateStyles withAts = stylesOf((ref, variant) -> ref.equals(REF)
                ? Optional.of(variant == TemplateVariant.ATS ? "body {} .ats {}" : "body {}")
                : Optional.empty());

        assertThat(html(withAts.styled(doc(TEMPLATE_META), TemplateVariant.ATS)))
                .contains("body {} .ats {}");
    }

    @Test
    void refusesATemplateWithoutAnAtsVersion() {
        TemplateStyles noAts = stylesOf((ref, variant) ->
                ref.equals(REF) && variant == TemplateVariant.VISUAL ? Optional.of("body {}") : Optional.empty());

        assertThat(noAts.styled(doc(TEMPLATE_META), TemplateVariant.ATS))
                .isEqualTo(new TemplateStylesResult.Problem("The template \"" + REF + "\" has no ATS version."));
    }

    @Test
    void movesEducationAndLanguagesAfterTheExperienceInTheAtsVersionOnly() {
        String html = page(
                "<section class=\"resume-contacts\">C</section><section class=\"resume-education\">E</section>"
                        + "<section class=\"resume-skills\">S</section><section class=\"resume-languages\">L</section>",
                "<section class=\"resume-experience\">X</section><section class=\"resume-projects\">P</section>");

        assertThat(order(templateStyles.styled(html, TemplateVariant.VISUAL)))
                .isEqualTo("page,columns,sidebar,contacts,education,skills,languages,main,experience,projects");
        assertThat(order(templateStyles.styled(html, TemplateVariant.ATS)))
                .isEqualTo("page,columns,sidebar,contacts,skills,main,experience,projects,education,languages");
    }

    @Test
    void writesTheSkillsAsCommaSeparatedLinesInTheAtsVersionOnly() {
        String html = body("<ul class=\"resume-skill-list\"><li><strong>Angular</strong></li> <li>RxJS</li></ul>");

        assertThat(html(templateStyles.styled(html, TemplateVariant.ATS)))
                .contains("<li><strong>Angular</strong>,</li> <li>RxJS</li></ul>");
        assertThat(html(templateStyles.styled(html, TemplateVariant.VISUAL))).doesNotContain(",</li>");
    }

    @Test
    void keepsASpaceAfterEachAtsSkillCommaWhenTheItemsAreWrittenWithoutOne() {
        String html = body(
                "<ul class=\"resume-skill-list\"><li>React, TypeScript</li><li>Angular</li>" + "<li>RxJS</li></ul>");

        assertThat(html(templateStyles.styled(html, TemplateVariant.ATS)))
                .contains("<li>React, TypeScript,</li> <li>Angular,</li> <li>RxJS</li></ul>");
    }

    @Test
    void endsEachSkillGroupTitleWithAColonInTheAtsVersionOnly() {
        String html = body("<div class=\"resume-skill-group\"><h3>Frontend</h3>"
                + "<ul class=\"resume-skill-list\"><li>RxJS</li></ul></div>");

        assertThat(html(templateStyles.styled(html, TemplateVariant.ATS))).contains("<h3>Frontend:</h3>");
        assertThat(html(templateStyles.styled(html, TemplateVariant.VISUAL))).contains("<h3>Frontend</h3>");
    }

    private static TemplateStyles stylesOf(BiFunction<String, TemplateVariant, Optional<String>> lookup) {
        TemplateLibrary templates = mock(TemplateLibrary.class);
        given(templates.refs()).willReturn(List.of(REF));
        given(templates.styles(any(), any()))
                .willAnswer(call -> lookup.apply(call.getArgument(0), call.getArgument(1)));
        return new TemplateStyles(templates);
    }

    private static String doc(String head) {
        return "<!doctype html>\n<html>\n  <head>\n" + head + "  </head>\n  <body></body>\n</html>\n";
    }

    private static String body(String content) {
        return doc(TEMPLATE_META).replace("<body></body>", "<body>" + content + "</body>");
    }

    private static String page(String sidebar, String main) {
        return body("<main class=\"resume-page\"><div class=\"resume-columns\">"
                + "<aside class=\"resume-sidebar\">" + sidebar + "</aside>"
                + "<div class=\"resume-main\">" + main + "</div></div></main>");
    }

    /** The resume- classes of the result in the order the document has them. */
    private static String order(TemplateStylesResult result) {
        Matcher classes = Pattern.compile("class=\"resume-(\\w+)\">").matcher(html(result));
        return classes.results().map(found -> found.group(1)).collect(Collectors.joining(","));
    }

    private static String html(TemplateStylesResult result) {
        assertThat(result).isInstanceOf(TemplateStylesResult.Styled.class);
        return ((TemplateStylesResult.Styled) result).html();
    }
}
