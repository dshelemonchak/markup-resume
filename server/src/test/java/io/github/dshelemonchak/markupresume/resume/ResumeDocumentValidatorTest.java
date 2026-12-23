package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;

import io.github.dshelemonchak.markupresume.resume.content.Contact;
import io.github.dshelemonchak.markupresume.resume.content.ContactKind;
import io.github.dshelemonchak.markupresume.resume.content.Person;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContentMapper;
import io.github.dshelemonchak.markupresume.resume.content.Summary;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.template.TemplateRef;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ResumeDocumentValidatorTest {

    private static final TemplateRef CLASSIC = new TemplateRef("classic", "1.0.0");

    private static final String SENT = """
            {
              "sections": [{"type": "summary", "title": "Summary", "paragraphs": ["Hi"]}],
              "title": "CV",
              "template": "classic",
              "person": {"name": "Alex", "headline": null, "contacts": [
                {"kind": "EMAIL", "label": "a@example.com", "href": "mailto:a@example.com"},
                {"kind": "LOCATION", "label": "Lisbon", "href": null}
              ]}
            }
            """;

    private static final ResumeContent PARSED = new ResumeContent(
            "CV",
            "classic",
            new Person(
                    "Alex",
                    null,
                    List.of(
                            new Contact(ContactKind.EMAIL, "a@example.com", "mailto:a@example.com"),
                            new Contact(ContactKind.LOCATION, "Lisbon", null))),
            List.of(new Summary("Summary", List.of("Hi"))));

    @Mock
    private TemplateLibrary templateLibrary;

    @InjectMocks
    private ResumeDocumentValidator validator;

    @BeforeEach
    void knowTheClassicTemplate() {
        lenient().when(templateLibrary.latest("classic")).thenReturn(Optional.of(CLASSIC));
        lenient().when(templateLibrary.names()).thenReturn(List.of("classic"));
        lenient()
                .when(templateLibrary.sections("classic"))
                .thenReturn(Optional.of(List.of("summary", "skills", "experience")));
    }

    @Test
    void returnsTheParsedContentItsCanonicalJsonAndTheLatestTemplate() {
        ResumeDocumentValidation result = validator.validate(SENT);

        assertThat(result)
                .isEqualTo(new ResumeDocumentValidation.Valid(
                        PARSED,
                        "{\"title\":\"CV\",\"template\":\"classic\",\"person\":{\"name\":\"Alex\",\"headline\":null,"
                                + "\"contacts\":[{\"kind\":\"EMAIL\",\"label\":\"a@example.com\","
                                + "\"href\":\"mailto:a@example.com\"},{\"kind\":\"LOCATION\",\"label\":\"Lisbon\","
                                + "\"href\":null}]},\"sections\":[{\"type\":\"summary\",\"title\":\"Summary\","
                                + "\"paragraphs\":[\"Hi\"]}]}",
                        CLASSIC));
    }

    @Test
    void givesTheSameCanonicalJsonBackForItsOwnOutput() {
        ResumeDocumentValidation.Valid first = (ResumeDocumentValidation.Valid) validator.validate(SENT);

        assertThat(validator.validate(first.json())).isEqualTo(first);
    }

    @Test
    void rejectsTextThatIsNotJson() {
        assertThat(validator.validate("<!doctype html><html></html>"))
                .isInstanceOfSatisfying(
                        ResumeDocumentValidation.Invalid.class,
                        invalid -> assertThat(invalid.problems())
                                .singleElement()
                                .satisfies(problem -> {
                                    assertThat(problem.path()).isNull();
                                    assertThat(problem.code()).isEqualTo(ResumeProblem.Code.MALFORMED);
                                    assertThat(problem.message())
                                            .startsWith("The content is not a CV in the expected JSON shape");
                                }));
    }

    @Test
    void rejectsJsonCutOffOrFollowedByMore() {
        assertThat(validator.validate(SENT.substring(0, SENT.length() / 2)))
                .isInstanceOf(ResumeDocumentValidation.Invalid.class);
        assertThat(validator.validate(SENT + "{}")).isInstanceOf(ResumeDocumentValidation.Invalid.class);
    }

    @Test
    void rejectsAnUnknownFieldAndAnUnknownSectionType() {
        assertThat(validator.validate(SENT.replace("\"title\": \"CV\",", "\"title\": \"CV\", \"style\": \"x\",")))
                .isInstanceOf(ResumeDocumentValidation.Invalid.class);
        assertThat(validator.validate(SENT.replace("\"type\": \"summary\"", "\"type\": \"awards\"")))
                .isInstanceOf(ResumeDocumentValidation.Invalid.class);
    }

    @Test
    void reportsEveryMissingFieldAtOnce() {
        String empty = """
                {"title": " ", "template": "classic", "person": {"name": "", "contacts": [null]}, "sections": []}
                """;

        assertThat(validator.validate(empty))
                .isEqualTo(new ResumeDocumentValidation.Invalid(List.of(
                        required("person.contacts[0]", "person.contacts[0].<list element> must not be null."),
                        required("person.name", "person.name must not be blank."),
                        required("title", "title must not be blank."))));
    }

    @Test
    void addressesAFieldDeepInsideASectionAsTheSentJsonHasIt() {
        String nested = """
                {"title": "CV", "template": "classic", "person": {"name": "Alex", "contacts": []}, "sections": [
                  {"type": "experience", "title": "Experience", "items": [
                    {"name": "Acme", "fromDate": "March 2019", "projects": [
                      {"fromDate": "March 2019", "role": " ", "achievements": [null]}]}]},
                  {"type": "summary", "title": "Summary", "paragraphs": [null]}]}
                """;

        assertThat(validator.validate(nested))
                .isEqualTo(new ResumeDocumentValidation.Invalid(List.of(
                        required(
                                "sections[0].items[0].projects[0].achievements[0]",
                                "sections[0].items[0].projects[0].achievements[0].<list element> must not be null."),
                        required(
                                "sections[0].items[0].projects[0].role",
                                "sections[0].items[0].projects[0].role must not be blank."),
                        required(
                                "sections[1].paragraphs[0]",
                                "sections[1].paragraphs[0].<list element> must not be null."))));
    }

    @Test
    void writesEachCodeToJsonByItsWireName() {
        assertThat(ResumeContentMapper.JSON.writeValueAsString(ResumeProblem.Code.values()))
                .isEqualTo("[\"required\",\"link-not-allowed\",\"section-not-accepted\",\"unknown-template\","
                        + "\"malformed\"]");
    }

    @Test
    void wantsTheTemplateKnown() {
        given(templateLibrary.latest("modern")).willReturn(Optional.empty());

        assertThat(validator.validate(SENT.replace("\"classic\"", "\"modern\"")))
                .isEqualTo(new ResumeDocumentValidation.Invalid(List.of(new ResumeProblem(
                        "template",
                        ResumeProblem.Code.UNKNOWN_TEMPLATE,
                        "Unknown template \"modern\"; use one of: classic."))));
    }

    @Test
    void rejectsASectionTheTemplateDoesNotDeclare() {
        String withProjects = SENT.replace(
                "\"sections\": [",
                "\"sections\": [{\"type\": \"projects\", \"title\": \"Open Source\", \"items\": []}, ");

        assertThat(validator.validate(withProjects))
                .isEqualTo(new ResumeDocumentValidation.Invalid(List.of(new ResumeProblem(
                        "sections[0]",
                        ResumeProblem.Code.SECTION_NOT_ACCEPTED,
                        "sections[0]: the template \"classic\" has no \"projects\" section; it accepts summary, skills,"
                                + " experience."))));
    }

    @Test
    void rendersADraftWithBlankAndMissingTexts() {
        String typing = """
                {"template": "classic", "person": {"contacts": []}, "sections": [{"type": "summary",
                  "title": " ", "paragraphs": []}]}
                """;

        assertThat(validator.checkDraft(typing))
                .isEqualTo(new ResumeDraftCheck.Renderable(new ResumeContent(
                        null, "classic", new Person(null, null, List.of()), List.of(new Summary(" ", List.of())))));
    }

    @Test
    void dropsFromADraftTheLinksAndSectionsThatCouldNotBeSaved() {
        String draft = SENT.replace("mailto:a@example.com\"", "javascript:alert(1)\"")
                .replace("\"href\": null", "\"href\": \"https://maps.example\"")
                .replace(
                        "\"sections\": [",
                        "\"sections\": [{\"type\": \"projects\", \"title\": \"Open Source\", \"items\": []}, ");

        assertThat(validator.checkDraft(draft))
                .isEqualTo(new ResumeDraftCheck.Renderable(new ResumeContent(
                        "CV",
                        "classic",
                        new Person(
                                "Alex",
                                null,
                                List.of(
                                        new Contact(ContactKind.EMAIL, "a@example.com", null),
                                        new Contact(ContactKind.LOCATION, "Lisbon", null))),
                        PARSED.sections())));
    }

    @Test
    void refusesADraftWithAMissingObjectListElementOrContactKind() {
        assertThat(validator.checkDraft("""
                        {"template": "classic", "person": {"contacts": [{"label": "x"}, null]}}
                        """))
                .isEqualTo(new ResumeDraftCheck.Invalid(List.of(
                        required("person.contacts[0].kind", "person.contacts[0].kind must not be null."),
                        required("person.contacts[1]", "person.contacts[1].<list element> must not be null."),
                        required("sections", "sections must not be null."))));
    }

    @Test
    void refusesADraftThatIsNotTheShapeOrNamesNoKnownTemplate() {
        for (String draft : List.of("{", "null")) {
            assertThat(validator.checkDraft(draft))
                    .isInstanceOfSatisfying(
                            ResumeDraftCheck.Invalid.class,
                            invalid -> assertThat(invalid.problems())
                                    .extracting(ResumeProblem::code)
                                    .containsExactly(ResumeProblem.Code.MALFORMED));
        }
        assertThat(validator.checkDraft("{\"person\": {\"contacts\": []}, \"sections\": []}"))
                .isInstanceOfSatisfying(
                        ResumeDraftCheck.Invalid.class,
                        invalid -> assertThat(invalid.problems())
                                .extracting(ResumeProblem::code)
                                .containsExactly(ResumeProblem.Code.UNKNOWN_TEMPLATE));
    }

    @ParameterizedTest
    @CsvSource({
        "'\"Alex\"', '\"Al\\u0000ex\"', person.name",
        "'[\"Hi\"]', '[\"Hi\", \"a\\u0000\"]', sections[0].paragraphs[1]"
    })
    void refusesANulCharacterWhichTheDatabaseCannotStore(String text, String withNul, String path) {
        String sent = SENT.replace(text, withNul);
        ResumeProblem problem = new ResumeProblem(
                path, ResumeProblem.Code.MALFORMED, path + ": the NUL character (U+0000) is not allowed.");

        assertThat(validator.validate(sent)).isEqualTo(new ResumeDocumentValidation.Invalid(List.of(problem)));
        assertThat(validator.checkDraft(sent)).isEqualTo(new ResumeDraftCheck.Invalid(List.of(problem)));
    }

    @Test
    void acceptsTheWrittenOutEscapeOfANulCharacter() {
        String sent = SENT.replace("\"Alex\"", "\"\\\\u0000\"");

        assertThat(validator.validate(sent)).isInstanceOf(ResumeDocumentValidation.Valid.class);
        assertThat(validator.checkDraft(sent)).isInstanceOf(ResumeDraftCheck.Renderable.class);
    }

    private static ResumeProblem required(String path, String message) {
        return new ResumeProblem(path, ResumeProblem.Code.REQUIRED, message);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "EMAIL|tel:+351000",
                "EMAIL|https://example.com",
                "PHONE|mailto:a@example.com",
                "GITHUB|mailto:a@example.com",
                "WEBSITE|javascript:alert(1)",
                "WEBSITE|JaVaScRiPt:alert(1)",
                "WEBSITE| javascript:alert(1)",
                "LINKEDIN|data:text/html,<script>alert(1)</script>",
                "TELEGRAM|//evil.example",
                "LOCATION|https://maps.example"
            })
    void rejectsALinkWithASchemeItsKindDoesNotAllow(ContactKind kind, String href) {
        String sent = SENT.replace(
                "{\"kind\": \"LOCATION\", \"label\": \"Lisbon\", \"href\": null}",
                "{\"kind\": \"" + kind + "\", \"label\": \"x\", \"href\": \"" + href.replace("\"", "\\\"") + "\"}");

        assertThat(validator.validate(sent))
                .isInstanceOfSatisfying(
                        ResumeDocumentValidation.Invalid.class,
                        invalid -> assertThat(invalid.problems())
                                .singleElement()
                                .satisfies(problem -> {
                                    assertThat(problem.path()).isEqualTo("person.contacts[1].href");
                                    assertThat(problem.code()).isEqualTo(ResumeProblem.Code.LINK_NOT_ALLOWED);
                                    assertThat(problem.message()).startsWith("person.contacts[1].href: ");
                                }));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {"WEBSITE|https://example.com", "GITHUB|http://github.com/x", "PHONE|tel:+351000"})
    void letsALinkWithItsKindsSchemeThrough(ContactKind kind, String href) {
        String sent = SENT.replace(
                "{\"kind\": \"LOCATION\", \"label\": \"Lisbon\", \"href\": null}",
                "{\"kind\": \"" + kind + "\", \"label\": \"x\", \"href\": \"" + href + "\"}");

        assertThat(validator.validate(sent)).isInstanceOf(ResumeDocumentValidation.Valid.class);
    }
}
