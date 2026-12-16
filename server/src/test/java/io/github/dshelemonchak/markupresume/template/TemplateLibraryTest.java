package io.github.dshelemonchak.markupresume.template;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The style library's own files, as the server reads them: packages/styles. */
class TemplateLibraryTest {

    private static final Path TEMPLATES = Path.of("../packages/styles/templates");
    private static final Path ATS = Path.of("../packages/styles/ats");
    private static final Path FONTS = Path.of("../packages/styles/fonts/inter");
    private static final Path ICONS = Path.of("../packages/styles/icons");

    private final TemplateLibrary templates = new TemplateLibrary(TEMPLATES.toString(), ATS.toString());

    @Test
    void answersTheTemplateCssOfAKnownReference() throws IOException {
        assertThat(templates.styles("classic@1.0.0", TemplateVariant.VISUAL))
                .contains(Files.readString(TEMPLATES.resolve("classic/template.css")));
    }

    @Test
    void appendsTheAtsCssToTheTemplateCssForTheAtsVersion() throws IOException {
        assertThat(templates.styles("classic@1.0.0", TemplateVariant.ATS))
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
    void readsTheSectionsATemplateDeclaresInItsTemplateHtml() {
        assertThat(templates.sections("classic"))
                .contains(List.of("summary", "skills", "education", "experience", "languages"));
        assertThat(templates.sections("dev-classic"))
                .contains(List.of("summary", "skills", "education", "experience", "projects", "languages"));
        assertThat(templates.sections("modern")).isEmpty();
    }

    @Test
    void answersTheLatestVersionOfATemplateByItsName() {
        assertThat(templates.latest("classic")).contains(new TemplateRef("classic", "1.0.0"));
        assertThat(templates.latest("modern")).isEmpty();
    }

    @Test
    void answersTheLatestVersionOfTheSameMajorToAReferenceToAnEarlierOne(@TempDir Path library) throws IOException {
        writeRules(library, "classic", "# Template \"classic\" (version 1.2.3)");
        Files.writeString(library.resolve("classic/template.css"), "body {}");
        TemplateLibrary later = new TemplateLibrary(library.toString(), library.toString());

        assertThat(later.styles("classic@1.0.0", TemplateVariant.VISUAL)).contains("body {}");
        assertThat(later.styles("classic@1.2.4", TemplateVariant.VISUAL)).isEmpty();
    }

    @Test
    void knowsNoLaterVersionAndNoOtherMajor() {
        assertThat(templates.styles("classic@1.0.1", TemplateVariant.VISUAL)).isEmpty();
        assertThat(templates.styles("classic@2.0.0", TemplateVariant.VISUAL)).isEmpty();
        assertThat(templates.styles("classic@0.0.4", TemplateVariant.VISUAL)).isEmpty();
    }

    @Test
    void knowsNeitherAnUnknownTemplateNorAReferenceThatIsNotOne() {
        assertThat(templates.styles("modern@0.0.1", TemplateVariant.VISUAL)).isEmpty();
        assertThat(templates.styles("classic", TemplateVariant.VISUAL)).isEmpty();
        assertThat(templates.styles("../classic@1.0.0", TemplateVariant.VISUAL)).isEmpty();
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

    @Test
    void servesEveryListedTemplateItsCssItsRulesAndItsExample() {
        for (String ref : templates.refs()) {
            assertThat(templates.styles(ref, TemplateVariant.VISUAL).orElseThrow())
                    .as(ref)
                    .contains(".resume-page");
            TemplateGuide guide = templates.guide(ref).orElseThrow();
            assertThat(guide.rules()).as(ref).contains("version " + ref.split("@")[1]);
            assertThat(guide.example()).as(ref).contains("\"template\": \"" + ref.split("@")[0] + "\"");
        }
    }

    @Test
    void givesEveryTemplateAnAtsVersionThatIsItsOwnCssWithTheOneColumnStylesAfterIt() {
        for (String ref : templates.refs()) {
            String ats = templates.styles(ref, TemplateVariant.ATS).orElseThrow();

            assertThat(ats)
                    .as(ref)
                    .startsWith(templates.styles(ref, TemplateVariant.VISUAL).orElseThrow());
            assertThat(ats).as(ref).contains(".resume-columns");
        }
    }

    @Test
    void quotesInTheRulesTheTemplateCssPageMarginLineHeightsSectionGapAndPageSize() {
        for (String ref : templates.refs()) {
            String css = templates.styles(ref, TemplateVariant.VISUAL).orElseThrow();
            String rules = templates.guide(ref).orElseThrow().rules();
            assertThat(rules).as(ref + " has no Page limits").contains("## Page limits");
            for (String name : List.of(
                    "--resume-page-margin",
                    "--resume-lh-body",
                    "--resume-lh-tight",
                    "--resume-lh-heading",
                    "--resume-section-gap")) {
                assertThat(rules)
                        .as(ref + " rules for " + name)
                        .contains("`" + name + "` " + pixels(css, name) + " px");
            }
            int width = Integer.parseInt(firstGroup(css, "\\.resume-page \\{[^}]*?\\bwidth:\\s*(\\d+)px"));
            int margin = Integer.parseInt(pixels(css, "--resume-page-margin"));
            long height = Math.round(width * 297.0 / 210);
            assertThat(rules).as(ref).contains(width + " × " + height + " px");
            assertThat(rules).as(ref).contains((width - 2 * margin) + " × " + (height - 2 * margin) + " px");
        }
    }

    @Test
    void tellsClaudeWhatToCutMergeSkillsFirstAndNeverShrinkTheType() {
        for (String ref : templates.refs()) {
            assertThat(templates.guide(ref).orElseThrow().rules())
                    .as(ref)
                    .contains("## When it does not fit", "**Merge skills.**", "Never shrink fonts");
        }
    }

    @Test
    void listsInTheRulesExactlyTheSectionsTheTemplateDeclares() {
        for (String name : templates.names()) {
            String rules = templates.guide(name).orElseThrow().rules();
            List<String> listed = Pattern.compile("`(\\w+)`")
                    .matcher(firstGroup(rules, "(?m)^Section types: (.*)\\.$"))
                    .results()
                    .map(type -> type.group(1))
                    .toList();

            assertThat(listed).as(name).isEqualTo(templates.sections(name).orElseThrow());
        }
    }

    @Test
    void usesInTheExampleOnlyTheSectionsTheTemplateDeclares() {
        for (String name : templates.names()) {
            String example = templates.guide(name).orElseThrow().example();
            List<String> used = Pattern.compile("\"type\": \"(\\w+)\"")
                    .matcher(example)
                    .results()
                    .map(type -> type.group(1))
                    .toList();

            assertThat(used).as(name).isNotEmpty();
            assertThat(templates.sections(name).orElseThrow()).as(name).containsAll(used);
        }
    }

    @Test
    void holdsInTheAssetFoldersTheFontsAndIconsTheClassicTemplateLoads() {
        Matcher urls = Pattern.compile("url\\('/api/v1/(fonts|icons)/([\\w.-]+)'\\)")
                .matcher(templates
                        .styles("classic@1.0.0", TemplateVariant.VISUAL)
                        .orElseThrow());
        int found = 0;
        while (urls.find()) {
            found++;
            Path dir = urls.group(1).equals("fonts") ? FONTS : ICONS;
            assertThat(dir.resolve(urls.group(2))).exists();
        }
        assertThat(found).isPositive();
    }

    private static String pixels(String css, String property) {
        return firstGroup(css, Pattern.quote(property) + ":\\s*(\\d+)px");
    }

    private static String firstGroup(String css, String regex) {
        Matcher match = Pattern.compile(regex).matcher(css);
        assertThat(match.find()).as(regex).isTrue();
        return match.group(1);
    }

    private static void writeRules(Path library, String template, String heading) throws IOException {
        Files.createDirectories(library.resolve(template));
        Files.writeString(library.resolve(template).resolve("rules.md"), heading + "\n\nRules.\n");
    }
}
