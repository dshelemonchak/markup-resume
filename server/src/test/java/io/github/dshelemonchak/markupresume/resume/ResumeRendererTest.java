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
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;
import org.junit.jupiter.api.Test;

/** The documents built from each template's own example.json. */
class ResumeRendererTest {

    private static final Path TEMPLATES = Path.of("../packages/styles/templates");
    private static final Path ATS = Path.of("../packages/styles/ats");

    private final TemplateLibrary templateLibrary = new TemplateLibrary(TEMPLATES.toString(), ATS.toString());
    private final ResumeRenderer renderer = new ResumeRenderer(templateLibrary, TEMPLATES.toString());
    private static final List<String> SECTION_TYPES = Arrays.stream(
                    Section.class.getAnnotation(JsonSubTypes.class).value())
            .map(JsonSubTypes.Type::name)
            .toList();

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
        assertThat(renderer.renderExample("unknown")).isEmpty();
        assertThat(renderer.renderExample("classic@1.0.0")).isEmpty();
    }

    @Test
    void rendersEverySectionTypeInEveryTemplateAndVariant() throws IOException {
        for (String template : templateLibrary.names()) {
            String example = Files.readString(TEMPLATES.resolve(template).resolve("example.json"));
            for (String type : SECTION_TYPES) {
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
    void putsEveryTextInsideAnElementThatThePdfCheckReads() throws IOException {
        for (String template : templateLibrary.names()) {
            for (TemplateVariant variant : TemplateVariant.values()) {
                Document document = Jsoup.parse(render(template, variant));

                assertThat(document.body()
                                .nodeStream(TextNode.class)
                                .filter(text -> !text.isBlank())
                                .filter(text ->
                                        ((Element) text.parent()).closest("h1, h2, h3, h4, h5, h6, p, li, dt, dd")
                                                == null)
                                .map(TextNode::text))
                        .as(template + " " + variant)
                        .isEmpty();
            }
        }
    }

    @Test
    void movesEveryEducationAndLanguagesSectionAfterTheExperienceInTheAtsVersion() {
        String sections = String.join(
                ", ",
                "{\"type\": \"education\", \"title\": \"First school\", \"items\": []}",
                "{\"type\": \"languages\", \"title\": \"First tongue\", \"items\": [\"English\"]}",
                "{\"type\": \"education\", \"title\": \"Second school\", \"items\": []}",
                "{\"type\": \"languages\", \"title\": \"Second tongue\", \"items\": [\"French\"]}",
                section("experience", employer("March 2019", null, project("March 2019", null, null))));
        for (String template : templateLibrary.names()) {
            assertThat(renderSparse(template, "[]", sections, TemplateVariant.ATS)
                            .select("section h2")
                            .eachText())
                    .as(template)
                    .containsExactly("Work", "First school", "Second school", "First tongue", "Second tongue");
        }
    }

    @Test
    void printsEverySummarySectionInOrderInEveryTemplate() {
        String summary = "{\"type\": \"summary\", \"title\": \"%s\", \"paragraphs\": []}";
        String sections = summary.formatted("About") + ", " + summary.formatted("Highlights");
        for (String template : templateLibrary.names()) {
            for (TemplateVariant variant : TemplateVariant.values()) {
                assertThat(renderSparse(template, "[]", sections, variant)
                                .select(".resume-summary h2")
                                .eachText())
                        .as(template + " " + variant)
                        .containsExactly("About", "Highlights");
            }
        }
    }

    @Test
    void movesEducationAndLanguagesAfterTheExperienceInTheAtsVersionOnly() throws IOException {
        assertThat(order(render("classic", TemplateVariant.VISUAL)))
                .containsSubsequence("summary", "skills", "education", "languages", "experience", "projects");
        assertThat(order(render("classic", TemplateVariant.ATS)))
                .containsSubsequence("summary", "skills", "experience", "projects", "education", "languages");

        assertThat(order(render("formal", TemplateVariant.VISUAL)))
                .containsSubsequence("summary", "skills", "education", "experience", "projects", "languages");
        assertThat(order(render("formal", TemplateVariant.ATS)))
                .containsSubsequence("summary", "skills", "experience", "projects", "education", "languages");

        assertThat(order(render("modern", TemplateVariant.VISUAL)))
                .containsSubsequence("summary", "skills", "experience", "education", "projects", "languages");
        assertThat(order(render("modern", TemplateVariant.ATS)))
                .containsSubsequence("summary", "skills", "experience", "projects", "education", "languages");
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
    void rendersTheSectionsInTheOrderOfTheTemplateWhateverTheOrderOfTheJson() throws IOException {
        for (String template : templateLibrary.names()) {
            ResumeContent content = ResumeContentMapper.JSON.readValue(
                    Files.readString(TEMPLATES.resolve(template).resolve("example.json")), ResumeContent.class);
            ResumeContent reversed = new ResumeContent(
                    content.title(),
                    content.template(),
                    content.person(),
                    content.sections().reversed());

            for (TemplateVariant variant : TemplateVariant.values()) {
                assertThat(order(renderer.render(reversed, variant).html()))
                        .as(template + " " + variant)
                        .filteredOn(SECTION_TYPES::contains)
                        .containsExactlyElementsOf(order(render(template, variant)).stream()
                                .filter(SECTION_TYPES::contains)
                                .toList());
            }
        }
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

    @Test
    void printsOneColonAfterTheSkillGroupTitlesInBothVariantsOfTheModernTemplate() throws IOException {
        for (TemplateVariant variant : TemplateVariant.values()) {
            Document document = Jsoup.parse(render("modern", variant));

            assertThat(document.select(".resume-skill-group > h3").eachText())
                    .as(variant.name())
                    .isNotEmpty()
                    .allSatisfy(heading -> assertThat(heading).endsWith(":"));
            assertThat(document.body().text()).as(variant.name()).doesNotContain("::");
        }
        String skills =
                "{\"type\": \"skills\", \"title\": \"Skills\", \"items\": [{\"heading\": \"Base: \", \"skills\": []}]}";
        String employer =
                employer("March 2019", null, project("March 2019", null, null)).replace("Northwind", "Acme:");
        String sections = String.join(", ", skills, section("experience", employer), section("projects", employer));
        for (TemplateVariant variant : TemplateVariant.values()) {
            Document document = renderSparse("modern", "[]", sections, variant);

            assertThat(document.select(".resume-skill-group > h3").eachText())
                    .as(variant.name())
                    .containsExactly("Base:");
            assertThat(document.select(".resume-employer-name").eachText())
                    .as(variant.name())
                    .containsExactly("Acme:", "Acme:");
        }
    }

    @Test
    void printsTheLocationBeforeTheOtherContactsInTheModernTemplate() {
        String location = "{\"kind\": \"LOCATION\", \"label\": \"Lisbon\"}";
        String email = "{\"kind\": \"EMAIL\", \"label\": \"alex@example.com\", \"href\": \"mailto:alex@example.com\"}";
        String experience = section("experience", employer("March 2019", null, project("March 2019", null, null)));

        Document both = renderSparse("modern", "[" + email + ", " + location + "]", experience);
        Document alone = renderSparse("modern", "[" + location + "]", experience);

        assertThat(both.select(".resume-location, .resume-contact").eachText())
                .containsExactly("Lisbon", "alex@example.com");
        assertThat(alone.select(".resume-location").text()).isEqualTo("Lisbon");
        assertThat(alone.select(".resume-contact-list")).isEmpty();
    }

    @Test
    void printsACellForEachDegreeAndForASchoolWithoutOneInTheModernTemplate() {
        String bare = "{\"name\": \"Night School\", \"degrees\": []}";
        String twice = """
                {"name": "Example University", "degrees": [
                 {"fromDate": "September 2015", "toDate": "June 2017", "degreeName": "Master"},
                 {"fromDate": "September 2011", "toDate": "June 2015", "degreeName": "Bachelor"}]}
                """;

        Document document = renderSparse("modern", "[]", section("education", bare + ", " + twice));

        assertThat(document.select(".resume-school > .resume-school-name").eachText())
                .containsExactly("Night School");
        assertThat(document.select(".resume-degree > .resume-school-name").eachText())
                .containsExactly("Example University", "Example University");
    }

    @Test
    void rendersNoDomainForABlankOneInTheFormalTemplate() {
        for (String domain : List.of("", "   ")) {
            String single = employer("March 2019", null, project("March 2019", null, domain));
            String several = employer(
                    "March 2019", null, project("May 2021", null, domain), project("March 2019", "April 2021", domain));
            for (String type : List.of("experience", "projects")) {
                for (String employer : List.of(single, several)) {
                    assertThat(renderSparse("formal", "[]", section(type, employer))
                                    .select(".resume-domain"))
                            .as(type + " \"" + domain + "\"")
                            .isEmpty();
                }
            }
        }
        for (String type : List.of("experience", "projects")) {
            String filled = employer("March 2019", null, project("March 2019", null, "Retail"));

            assertThat(renderSparse("formal", "[]", section(type, filled))
                            .select(".resume-domain")
                            .text())
                    .isEqualTo("Retail");
        }
    }

    @Test
    void printsTheStackInEveryTemplateAndVariantUnlessItIsBlank() {
        for (String template : templateLibrary.names()) {
            for (TemplateVariant variant : TemplateVariant.values()) {
                for (String type : List.of("experience", "projects")) {
                    assertThat(renderStack(template, variant, type, "Java, Kafka")
                                    .select(".resume-" + type + " .resume-achievements + .resume-stack")
                                    .text())
                            .as(template + " " + variant + " " + type)
                            .isEqualTo("Stack: Java, Kafka");
                    for (String stack : Arrays.asList(null, "", "   ")) {
                        assertThat(renderStack(template, variant, type, stack).select(".resume-stack"))
                                .as(template + " " + variant + " " + type + " \"" + stack + "\"")
                                .isEmpty();
                    }
                }
            }
        }
    }

    private Document renderStack(String template, TemplateVariant variant, String type, String stack) {
        String project = """
                {"fromDate": "March 2019", "toDate": null, "role": "Engineer", "domain": null, "achievements": [],
                 "stack": %s}
                """.formatted(quoted(stack));
        String json = """
                {"title": "Stack", "template": "%s",
                 "person": {"name": "Alex Morgan", "headline": null, "contacts": []},
                 "sections": [%s]}
                """.formatted(template, section(type, employer("March 2019", null, project)));
        return Jsoup.parse(renderJson(json, variant));
    }

    @Test
    void printsASingleProjectsDatesInTheFormalTemplateOnlyWhenTheyDifferFromTheEmployers() {
        for (String toDate : Arrays.asList(null, "April 2021")) {
            String same = employer("March 2019", toDate, project("March 2019", toDate, null));
            String different = employer("March 2019", toDate, project("May 2019", toDate, null));

            assertThat(renderSparse("formal", "[]", section("experience", same))
                            .select(".resume-employer .resume-dates"))
                    .as("same, to " + toDate)
                    .hasSize(1);
            assertThat(renderSparse("formal", "[]", section("experience", different))
                            .select(".resume-employer .resume-dates"))
                    .as("different, to " + toDate)
                    .hasSize(2);
        }
    }

    @Test
    void rendersSparseContentInTheFormalTemplate() {
        String experience = section("experience", employer("March 2019", null, project("March 2019", null, null)));

        Document bare = renderSparse("formal", "[]", experience);
        Document unlinked = renderSparse("formal", "[{\"kind\": \"LOCATION\", \"label\": \"Lisbon\"}]", experience);

        assertThat(bare.select(".resume-headline, .resume-contact-list, .resume-domain"))
                .isEmpty();
        assertThat(bare.select(".resume-role").text()).isEqualTo("Engineer");
        assertThat(unlinked.select(".resume-contact").text()).isEqualTo("Lisbon");
        assertThat(unlinked.select(".resume-contact a")).isEmpty();
    }

    private Document renderSparse(String template, String contacts, String section) {
        return renderSparse(template, contacts, section, TemplateVariant.VISUAL);
    }

    private Document renderSparse(String template, String contacts, String section, TemplateVariant variant) {
        String json = """
                {"title": "Sparse", "template": "%s",
                 "person": {"name": "Alex Morgan", "headline": null, "contacts": %s},
                 "sections": [%s]}
                """.formatted(template, contacts, section);
        return Jsoup.parse(renderJson(json, variant));
    }

    private static String section(String type, String employer) {
        return """
                {"type": "%s", "title": "Work", "items": [%s]}
                """.formatted(type, employer);
    }

    private static String employer(String fromDate, String toDate, String... projects) {
        return """
                {"name": "Northwind", "fromDate": %s, "toDate": %s, "projects": [%s]}
                """.formatted(quoted(fromDate), quoted(toDate), String.join(",", projects));
    }

    private static String project(String fromDate, String toDate, String domain) {
        return """
                {"fromDate": %s, "toDate": %s, "role": "Engineer", "domain": %s, "achievements": []}
                """.formatted(quoted(fromDate), quoted(toDate), quoted(domain));
    }

    private static String quoted(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private String render(String template, TemplateVariant variant) throws IOException {
        return renderJson(Files.readString(TEMPLATES.resolve(template).resolve("example.json")), variant);
    }

    private String renderJson(String json, TemplateVariant variant) {
        ResumeContent content = ResumeContentMapper.JSON.readValue(json, ResumeContent.class);
        return renderer.render(content, variant).html();
    }

    private static List<String> order(String html) {
        Matcher classes = Pattern.compile("class=\"resume-(\\w+)\"").matcher(html);
        return classes.results().map(found -> found.group(1)).collect(Collectors.toList());
    }
}
