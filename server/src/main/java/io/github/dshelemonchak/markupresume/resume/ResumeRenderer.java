package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.resume.content.Education;
import io.github.dshelemonchak.markupresume.resume.content.Employer;
import io.github.dshelemonchak.markupresume.resume.content.Experience;
import io.github.dshelemonchak.markupresume.resume.content.Languages;
import io.github.dshelemonchak.markupresume.resume.content.Project;
import io.github.dshelemonchak.markupresume.resume.content.Projects;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContentMapper;
import io.github.dshelemonchak.markupresume.resume.content.RichText;
import io.github.dshelemonchak.markupresume.resume.content.School;
import io.github.dshelemonchak.markupresume.resume.content.Section;
import io.github.dshelemonchak.markupresume.resume.content.Skills;
import io.github.dshelemonchak.markupresume.resume.content.Summary;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jsoup.Jsoup;
import org.jsoup.nodes.DataNode;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.FileTemplateResolver;

/**
 * Renders a {@link ResumeContent} to HTML through its template's {@code template.html} (ADR-0031), then puts the
 * template's CSS into the rendered document.
 */
@Component
public class ResumeRenderer {

    private static final String LIBRARY_STYLE_ID = "resume-lib";

    private static final List<String> ATS_LAST_SECTIONS =
            List.of("section.resume-education", "section.resume-languages");

    private final TemplateLibrary templateLibrary;
    private final TemplateEngine templateEngine;

    public ResumeRenderer(TemplateLibrary templateLibrary, @Value("${markup.templates.dir}") String templatesDir) {
        this.templateLibrary = templateLibrary;
        FileTemplateResolver resolver = new FileTemplateResolver();
        resolver.setPrefix(templatesDir + "/");
        resolver.setSuffix("/template.html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setCacheable(false);
        this.templateEngine = new TemplateEngine();
        this.templateEngine.setTemplateResolver(resolver);
    }

    public RenderedResume render(ResumeContent content, TemplateVariant variant) {
        if (!templateLibrary.names().contains(content.template())) {
            throw new IllegalArgumentException("Unknown template \"" + content.template() + "\"");
        }
        String rendered = templateEngine.process(content.template(), modelOf(content));
        Document document = Jsoup.parse(rendered);
        document.outputSettings().prettyPrint(false);
        putStylesInto(document, content.template(), variant);
        if (variant == TemplateVariant.ATS) {
            restyleAsAtsCopy(document);
        }
        return new RenderedResume(document.outerHtml());
    }

    public Optional<RenderedResume> renderExample(String templateName) {
        if (!templateLibrary.names().contains(templateName)) {
            return Optional.empty();
        }
        return templateLibrary
                .guide(templateName)
                .map(guide -> render(
                        ResumeContentMapper.JSON.readValue(guide.example(), ResumeContent.class),
                        TemplateVariant.VISUAL));
    }

    private Context modelOf(ResumeContent content) {
        List<SectionView> sections =
                content.sections().stream().map(ResumeRenderer::toView).toList();
        Context context = new Context();
        context.setVariable("title", content.title());
        context.setVariable("person", content.person());
        context.setVariable("sections", sections);
        context.setVariable(
                "summary",
                sections.stream()
                        .filter(SummaryView.class::isInstance)
                        .findFirst()
                        .orElse(null));
        context.setVariable(
                "sidebar",
                sections.stream()
                        .filter(section -> section instanceof SkillsView
                                || section instanceof EducationView
                                || section instanceof LanguagesView)
                        .toList());
        context.setVariable(
                "main",
                sections.stream()
                        .filter(section -> section instanceof ExperienceView || section instanceof ProjectsView)
                        .toList());
        return context;
    }

    private sealed interface SectionView
            permits SummaryView, SkillsView, EducationView, ExperienceView, ProjectsView, LanguagesView {
        String kind();
    }

    public record SummaryView(String title, List<List<RichText.Fragment>> paragraphs) implements SectionView {
        public String kind() {
            return "summary";
        }
    }

    public record SkillsView(String title, List<SkillGroupView> items) implements SectionView {
        public String kind() {
            return "skills";
        }
    }

    public record SkillGroupView(String heading, List<List<RichText.Fragment>> skills) {}

    public record EducationView(String title, List<School> items) implements SectionView {
        public String kind() {
            return "education";
        }
    }

    public record LanguagesView(String title, List<String> items) implements SectionView {
        public String kind() {
            return "languages";
        }
    }

    public record ExperienceView(String title, List<EmployerView> items) implements SectionView {
        public String kind() {
            return "experience";
        }
    }

    public record ProjectsView(String title, List<EmployerView> items) implements SectionView {
        public String kind() {
            return "projects";
        }
    }

    public record EmployerView(String name, String fromDate, String toDate, List<ProjectView> projects) {}

    public record ProjectView(
            String fromDate, String toDate, String role, String domain, List<List<RichText.Fragment>> achievements) {}

    private static SectionView toView(Section section) {
        return switch (section) {
            case Summary summary -> new SummaryView(summary.title(), rich(summary.paragraphs()));
            case Skills skills ->
                new SkillsView(
                        skills.title(),
                        skills.items().stream()
                                .map(group -> new SkillGroupView(group.heading(), rich(group.skills())))
                                .toList());
            case Education education -> new EducationView(education.title(), education.items());
            case Languages languages -> new LanguagesView(languages.title(), languages.items());
            case Experience experience ->
                new ExperienceView(
                        experience.title(),
                        experience.items().stream()
                                .map(ResumeRenderer::toEmployerView)
                                .toList());
            case Projects projects ->
                new ProjectsView(
                        projects.title(),
                        projects.items().stream()
                                .map(ResumeRenderer::toEmployerView)
                                .toList());
        };
    }

    private static EmployerView toEmployerView(Employer employer) {
        return new EmployerView(
                employer.name(),
                employer.fromDate(),
                employer.toDate(),
                employer.projects().stream().map(ResumeRenderer::toProjectView).toList());
    }

    private static ProjectView toProjectView(Project project) {
        return new ProjectView(
                project.fromDate(), project.toDate(), project.role(), project.domain(), rich(project.achievements()));
    }

    private static List<List<RichText.Fragment>> rich(List<String> lines) {
        return lines.stream().map(RichText::fragments).toList();
    }

    /** Puts the template's CSS into {@code <style id="resume-lib">} at the end of the head. */
    private void putStylesInto(Document document, String templateName, TemplateVariant variant) {
        String ref = templateLibrary.refs().stream()
                .filter(known -> known.startsWith(templateName + "@"))
                .findFirst()
                .orElseThrow(
                        () -> new IllegalStateException("No known reference for template \"" + templateName + "\""));
        String css = templateLibrary
                .styles(ref, variant)
                .orElseThrow(() -> new IllegalStateException("No styles for template \"" + ref + "\""));
        document.head().children().stream()
                .filter(element -> element.normalName().equals("style")
                        && element.attr("id").equals(LIBRARY_STYLE_ID))
                .toList()
                .forEach(Element::remove);
        document.head()
                .appendElement("style")
                .attr("id", LIBRARY_STYLE_ID)
                .attr("data-resume-lib", ref)
                .appendChild(new DataNode("\n" + css.stripTrailing() + "\n"));
    }

    /** The ATS version's section reorder, comma-joined skills and colon-suffixed group titles. */
    private static void restyleAsAtsCopy(Document document) {
        moveIntoAtsOrder(document);
        putCommasBetweenSkills(document);
        putColonsAfterSkillGroupTitles(document);
    }

    private static void putColonsAfterSkillGroupTitles(Document document) {
        document.select("div.resume-skill-group > h3:first-child").stream()
                .filter(Element::hasText)
                .forEach(title -> title.appendText(":"));
    }

    private static void putCommasBetweenSkills(Document document) {
        for (Element list : document.select("ul.resume-skill-list")) {
            List<Node> nodes = new ArrayList<>(list.childNodes());
            List<Node> rebuilt = new ArrayList<>(nodes.size());
            int index = 0;
            while (index < nodes.size()) {
                Node node = nodes.get(index);
                rebuilt.add(node);
                index++;
                if (!isListItem(node)) {
                    continue;
                }
                int next = index;
                while (next < nodes.size() && !(nodes.get(next) instanceof Element)) {
                    next++;
                }
                if (next < nodes.size() && isListItem(nodes.get(next))) {
                    ((Element) node).appendText(",");
                    rebuilt.add(new TextNode(" "));
                    for (; index < next; index++) {
                        if (!(nodes.get(index) instanceof TextNode text && text.isBlank())) {
                            rebuilt.add(nodes.get(index));
                        }
                    }
                }
            }
            list.empty();
            list.appendChildren(rebuilt);
        }
    }

    private static boolean isListItem(Node node) {
        return node instanceof Element element && element.normalName().equals("li");
    }

    private static void moveIntoAtsOrder(Document document) {
        List<Element> moved = ATS_LAST_SECTIONS.stream()
                .map(document::selectFirst)
                .filter(Objects::nonNull)
                .toList();
        Element lastLeft = document.select("section").stream()
                .filter(section -> moved.stream().noneMatch(movedSection -> isSameOrInside(section, movedSection)))
                .reduce((first, second) -> second)
                .map(ResumeRenderer::outermostSection)
                .orElse(null);
        if (lastLeft == null) {
            return;
        }
        Element anchor = lastLeft;
        for (Element section : moved) {
            section.remove();
            anchor.after(section);
            anchor = section;
        }
    }

    private static boolean isSameOrInside(Element element, Element container) {
        return element == container || element.parents().stream().anyMatch(parent -> parent == container);
    }

    private static Element outermostSection(Element section) {
        return section.parents().stream()
                .filter(parent -> parent.normalName().equals("section"))
                .reduce((first, second) -> second)
                .orElse(section);
    }
}
