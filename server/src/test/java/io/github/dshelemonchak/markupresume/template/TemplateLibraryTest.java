package io.github.dshelemonchak.markupresume.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The style library's own files, as the server reads them: packages/styles, the same folders Node reads. */
class TemplateLibraryTest {

    private static final Path TEMPLATES = Path.of("../packages/styles/templates");
    private static final Path ATS = Path.of("../packages/styles/ats");

    private final TemplateLibrary templates = new TemplateLibrary(TEMPLATES.toString(), ATS.toString());

    @Test
    void answersTheTemplateCssOfAKnownReference() throws IOException {
        assertThat(templates.styles("classic@0.0.4", TemplateVariant.VISUAL))
                .contains(Files.readString(TEMPLATES.resolve("classic/template.css")));
    }

    @Test
    void appendsTheAtsCssToTheTemplateCssForTheAtsVersion() throws IOException {
        assertThat(templates.styles("classic@0.0.4", TemplateVariant.ATS))
                .contains(Files.readString(TEMPLATES.resolve("classic/template.css")) + "\n"
                        + Files.readString(ATS.resolve("classic.css")));
    }

    /** Every template of the library has an ATS version, so this one is built from files of its own. */
    @Test
    void knowsNoAtsVersionOfATemplateWithoutAnAtsStylesheet(@TempDir Path library) throws IOException {
        Files.createDirectories(library.resolve("templates/classic"));
        Files.writeString(library.resolve("templates/classic/template.css"), "body {}");
        Files.writeString(library.resolve("templates/classic/rules.md"), "# Template \"classic\" (version 0.0.4)\n");
        Files.createDirectory(library.resolve("ats"));
        TemplateLibrary withoutAts = new TemplateLibrary(
                library.resolve("templates").toString(), library.resolve("ats").toString());

        assertThat(withoutAts.styles("classic@0.0.4", TemplateVariant.VISUAL)).contains("body {}");
        assertThat(withoutAts.styles("classic@0.0.4", TemplateVariant.ATS)).isEmpty();
    }

    @Test
    void readsTheMarkupSchemaOfATemplateInTheOrderTheFileHasIt() {
        MarkupSchema schema = templates.schema("classic@0.0.4").orElseThrow();

        assertThat(schema.plainElements()).contains("p", "ul", "li", "a", "strong", "time", "span");
        assertThat(schema.classes().keySet().iterator().next()).isEqualTo("resume-page");
        assertThat(schema.classes().get("resume-page"))
                .isEqualTo(new MarkupSchema.ClassRule(List.of("main"), List.of(), null, List.of()));
        assertThat(schema.classes().get("resume-contact").oneOf()).contains("resume-contact-email");
    }

    @Test
    void knowsTheMarkupSchemaOfNoOtherTemplate() {
        assertThat(templates.schema("modern@1.0.0")).isEmpty();
    }

    @Test
    void answersTheLatestVersionOfTheSameMajorToADocumentWrittenAgainstAnEarlierOne() {
        assertThat(templates.styles("classic@0.0.1", TemplateVariant.VISUAL))
                .isEqualTo(templates.styles("classic@0.0.4", TemplateVariant.VISUAL));
    }

    @Test
    void knowsNoLaterVersionAndNoOtherMajor() {
        assertThat(templates.styles("classic@0.0.5", TemplateVariant.VISUAL)).isEmpty();
        assertThat(templates.styles("classic@1.0.0", TemplateVariant.VISUAL)).isEmpty();
    }

    @Test
    void knowsNeitherAnUnknownTemplateNorAReferenceThatIsNotOne() {
        assertThat(templates.styles("modern@0.0.1", TemplateVariant.VISUAL)).isEmpty();
        assertThat(templates.styles("classic", TemplateVariant.VISUAL)).isEmpty();
        assertThat(templates.styles("../classic@0.0.4", TemplateVariant.VISUAL)).isEmpty();
    }

    @Test
    void givesTheGuideOfTheLatestVersionForATemplatesName() {
        String ref = templates.refs().getFirst();

        assertThat(templates.names().getFirst()).isEqualTo(ref.substring(0, ref.indexOf('@')));
        assertThat(templates.guide(templates.names().getFirst())).isPresent().isEqualTo(templates.guide(ref));
        assertThat(templates.guide("modern")).isEmpty();
    }

    @Test
    void listsEveryFolderAtTheVersionItsRulesHeadingNames(@TempDir Path library) throws IOException {
        writeRules(library, "dev-classic", "# Template \"dev-classic\" (version 0.0.2)");
        writeRules(library, "classic", "# Template \"classic\" (version 1.2.3)");

        assertThat(new TemplateLibrary(library.toString(), library.toString()).refs())
                .containsExactly("classic@1.2.3", "dev-classic@0.0.2");
    }

    @Test
    void refusesToStartWithAFolderWhoseRulesHeadingNamesNoVersionOfIt(@TempDir Path library) throws IOException {
        writeRules(library, "classic", "# Template \"modern\" (version 0.0.1)");

        assertThatThrownBy(() -> new TemplateLibrary(library.toString(), library.toString()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("classic");
    }

    private static void writeRules(Path library, String template, String heading) throws IOException {
        Files.createDirectories(library.resolve(template));
        Files.writeString(library.resolve(template).resolve("rules.md"), heading + "\n\nRules.\n");
    }
}
