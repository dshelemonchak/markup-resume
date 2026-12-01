package io.github.dshelemonchak.markupresume.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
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

    /**
     * The versions here and in packages/styles/src/index.ts must say the same thing, or a CV would get the styles of
     * a version it does not name. A template's rules.md heading carries the version a release bumps.
     */
    @Test
    void namesEveryTemplateOfTheStyleLibraryAtItsCurrentVersion() throws IOException {
        try (Stream<Path> folders = Files.list(TEMPLATES)) {
            List<String> onDisk = folders.filter(Files::isDirectory)
                    .map(TemplateLibraryTest::refOf)
                    .sorted()
                    .toList();
            assertThat(templates.refs()).containsExactlyInAnyOrderElementsOf(onDisk);
        }
    }

    /** "classic@0.0.4" from the heading of the template's rules.md: # Template "classic" (version 0.0.4). */
    private static String refOf(Path folder) {
        try {
            String heading = Files.readAllLines(folder.resolve("rules.md")).getFirst();
            assertThat(heading).matches("# Template \"" + folder.getFileName() + "\" \\(version \\d+\\.\\d+\\.\\d+\\)");
            return folder.getFileName() + "@" + heading.replaceAll(".*\\(version (.*)\\)", "$1");
        } catch (IOException unreadable) {
            throw new AssertionError(unreadable);
        }
    }
}
