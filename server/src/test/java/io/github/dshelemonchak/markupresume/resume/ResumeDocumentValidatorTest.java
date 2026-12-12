package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.dshelemonchak.markupresume.template.MarkupSchema;
import io.github.dshelemonchak.markupresume.template.MarkupSchema.ClassRule;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.template.TemplateRef;
import io.github.dshelemonchak.markupresume.template.TemplateStyles;
import io.github.dshelemonchak.markupresume.template.TemplateStylesResult;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** The same documents as validateResumeDocument in packages/app. */
@ExtendWith(MockitoExtension.class)
class ResumeDocumentValidatorTest {

    private static final String REF = "classic@0.0.3";

    private static final MarkupSchema SCHEMA = new MarkupSchema(
            List.of("p"), Map.of("resume-page", new ClassRule(List.of("main"), List.of(), null, null)));

    private static final String SENT = """
            <!doctype html><html><head>\
            <meta name="resume:title" content="CV"><meta name="resume:template" content="classic@0.0.3">\
            </head><body><main class="resume-page"><p>Hi</main></body></html>""";

    /** What the template styles make of it: the document the checks and the canonical form are taken from. */
    private static final String STYLED =
            SENT.replace("</head>", "<style id=\"resume-lib\" data-resume-lib=\"classic@0.0.3\">p {}</style></head>");

    @Mock
    private TemplateStyles templateStyles;

    @Mock
    private TemplateLibrary templateLibrary;

    @InjectMocks
    private ResumeDocumentValidator validator;

    @Test
    void returnsTheStyledDocumentAsItWillBeStoredAndTheTemplateItNames() {
        given(templateStyles.styled(SENT, TemplateVariant.VISUAL)).willReturn(new TemplateStylesResult.Styled(STYLED));
        given(templateLibrary.schema(REF)).willReturn(Optional.of(SCHEMA));

        ResumeDocumentValidation result = validator.validate(SENT);

        // The canonical form of the parse the checks ran on: the unclosed <p> is closed where a browser closes it.
        assertThat(result)
                .isEqualTo(new ResumeDocumentValidation.Valid(
                        STYLED.replace("<p>Hi</main>", "<p>Hi</p></main>"), new TemplateRef("classic", "0.0.3")));
    }

    @Test
    void checksTheDocumentTheTemplateStylesWentInto() {
        String withHandler =
                STYLED.replace("<main class=\"resume-page\">", "<main class=\"resume-page\" onclick=\"x()\">");
        given(templateStyles.styled(SENT, TemplateVariant.VISUAL))
                .willReturn(new TemplateStylesResult.Styled(withHandler));
        given(templateLibrary.schema(REF)).willReturn(Optional.of(SCHEMA));

        ResumeDocumentValidation result = validator.validate(SENT);

        assertThat(result)
                .isEqualTo(new ResumeDocumentValidation.Invalid(
                        List.of("The onclick attribute on <main> is not allowed.")));
    }

    @Test
    void wantsTheTemplateNamed() {
        String untemplated = SENT.replace("<meta name=\"resume:template\" content=\"classic@0.0.3\">", "");
        given(templateStyles.styled(untemplated, TemplateVariant.VISUAL))
                .willReturn(new TemplateStylesResult.Styled(untemplated));

        ResumeDocumentValidation result = validator.validate(untemplated);

        assertThat(result)
                .isEqualTo(new ResumeDocumentValidation.Invalid(List.of(
                        "The document must name its template in <meta name=\"resume:template\" " + "content=\"…\">.")));
        // Nothing to check the markup against, so no schema is read.
        verify(templateLibrary, never()).schema(any());
    }

    @Test
    void wantsTheTemplateKnown() {
        String unknown = SENT.replace(REF, "modern@1");
        given(templateStyles.styled(unknown, TemplateVariant.VISUAL))
                .willReturn(new TemplateStylesResult.Problem(
                        "Unknown template \"modern@1\" in resume:template; use one of: \"classic@0.0.3\"."));

        ResumeDocumentValidation result = validator.validate(unknown);

        assertThat(result)
                .isEqualTo(new ResumeDocumentValidation.Invalid(
                        List.of("Unknown template \"modern@1\" in resume:template; use one of: \"classic@0.0.3\".")));
        verify(templateLibrary, never()).schema(any());
    }

    @Test
    void reportsEveryDocumentProblemAtOnce() {
        String notADocument = "<p>no document</p>";
        given(templateStyles.styled(notADocument, TemplateVariant.VISUAL))
                .willReturn(new TemplateStylesResult.Styled(notADocument));

        ResumeDocumentValidation result = validator.validate(notADocument);

        assertThat(result)
                .isInstanceOfSatisfying(
                        ResumeDocumentValidation.Invalid.class,
                        invalid -> assertThat(invalid.problems()).hasSize(4));
    }
}
