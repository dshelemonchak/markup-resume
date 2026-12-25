package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContentMapper;
import io.github.dshelemonchak.markupresume.resume.content.Section;
import io.github.dshelemonchak.markupresume.resume.content.Skills;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

/** The documents built from each template's own example.json. */
class ResumeRendererTest {

    private static final Path TEMPLATES = Path.of("../packages/styles/templates");
    private static final Path ATS = Path.of("../packages/styles/ats");

    private final TemplateLibrary templateLibrary = new TemplateLibrary(TEMPLATES.toString(), ATS.toString());
    private final ResumeRenderer renderer = new ResumeRenderer(templateLibrary, TEMPLATES.toString());

    @Test
    void rendersTheClassicExampleWithItsStylesAndStructure() throws IOException {
        String html = render("classic", TemplateVariant.VISUAL);

        assertThat(html).contains("<h1 class=\"resume-name\">Alex Morgan</h1>");
        assertThat(html).contains("<b>8 years</b><span> of experience");
        assertThat(html).contains("<style id=\"resume-lib\" data-resume-lib=\"classic");
        assertThat(html)
                .contains(Files.readString(TEMPLATES.resolve("classic/template.css"))
                        .stripTrailing());
    }

    @Test
    void rendersEveryTemplatesOwnExample() {
        for (String template : templateLibrary.names()) {
            assertThat(renderer.renderExample(template).orElseThrow().html())
                    .contains("Alex Morgan")
                    .contains("data-resume-lib=\"" + template + "@");
        }
    }

    @Test
    void rendersNoExampleForAnythingButATemplateName() {
        assertThat(renderer.renderExample("modern")).isEmpty();
        assertThat(renderer.renderExample("classic@1.0.0")).isEmpty();
    }

    @Test
    void rendersEverySectionTypeInEveryTemplateAndVariant() throws IOException {
        List<String> types = Arrays.stream(
                        Section.class.getAnnotation(JsonSubTypes.class).value())
                .map(JsonSubTypes.Type::name)
                .toList();

        for (String template : templateLibrary.names()) {
            String example = Files.readString(TEMPLATES.resolve(template).resolve("example.json"));
            for (String type : types) {
                assertThat(example).as(template + " example").contains("\"type\": \"" + type + "\"");
                for (TemplateVariant variant : TemplateVariant.values()) {
                    assertThat(render(template, variant))
                            .as(template + " " + variant)
                            .contains("class=\"resume-" + type + "\"");
                }
            }
        }
    }

    @Test
    void movesEducationAndLanguagesAfterTheExperienceInTheAtsVersionOnly() throws IOException {
        assertThat(order(render("classic", TemplateVariant.VISUAL)))
                .containsSubsequence("education", "languages", "experience");
        assertThat(order(render("classic", TemplateVariant.ATS)))
                .containsSubsequence("skills", "experience", "projects", "education", "languages");
    }

    @Test
    void writesTheSkillsAsCommaSeparatedLinesAndColonedGroupTitlesInTheAtsVersionOnly() throws IOException {
        String visual = render("classic", TemplateVariant.VISUAL);
        String ats = render("classic", TemplateVariant.ATS);

        assertThat(visual).doesNotContain(",</li>");
        assertThat(visual).contains("<h3>Frontend</h3>");
        assertThat(ats).contains("<b>Angular</b>,</li>");
        assertThat(ats).contains("<h3>Frontend:</h3>");
    }

    @Test
    void rendersTheSectionsOfTheFormalExampleInTheOrderOfItsJson() throws IOException {
        String example = Files.readString(TEMPLATES.resolve("formal/example.json"));
        List<String> types = Pattern.compile("\"type\":\\s*\"(\\w+)\"")
                .matcher(example)
                .results()
                .map(found -> found.group(1))
                .toList();

        assertThat(order(render("formal", TemplateVariant.VISUAL)).stream().filter(types::contains))
                .containsExactlyElementsOf(types);
    }

    @Test
    void addsOnlyColonsToTheSkillGroupTitlesInTheFormalAtsVersion() throws IOException {
        String json = Files.readString(TEMPLATES.resolve("formal/example.json"));
        List<String> headings = ResumeContentMapper.JSON.readValue(json, ResumeContent.class).sections().stream()
                .filter(Skills.class::isInstance)
                .flatMap(section -> ((Skills) section).items().stream())
                .map(group -> group.heading())
                .toList();

        String text = Jsoup.parse(render("formal", TemplateVariant.ATS)).body().text();

        assertThat(text).doesNotContain(",,", "::");
        assertThat(headings).isNotEmpty().allSatisfy(heading -> assertThat(text).contains(heading + ":"));
    }

    private String render(String template, TemplateVariant variant) throws IOException {
        String json = Files.readString(TEMPLATES.resolve(template).resolve("example.json"));
        ResumeContent content = ResumeContentMapper.JSON.readValue(json, ResumeContent.class);
        return renderer.render(content, variant).html();
    }

    private static List<String> order(String html) {
        Matcher classes = Pattern.compile("class=\"resume-(\\w+)\"").matcher(html);
        return classes.results().map(found -> found.group(1)).collect(Collectors.toList());
    }
}
