package io.github.dshelemonchak.markupresume.resume.migration;

import io.github.dshelemonchak.markupresume.resume.content.Contact;
import io.github.dshelemonchak.markupresume.resume.content.ContactKind;
import io.github.dshelemonchak.markupresume.resume.content.Degree;
import io.github.dshelemonchak.markupresume.resume.content.Education;
import io.github.dshelemonchak.markupresume.resume.content.Employer;
import io.github.dshelemonchak.markupresume.resume.content.Experience;
import io.github.dshelemonchak.markupresume.resume.content.Languages;
import io.github.dshelemonchak.markupresume.resume.content.Person;
import io.github.dshelemonchak.markupresume.resume.content.Project;
import io.github.dshelemonchak.markupresume.resume.content.Projects;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.resume.content.School;
import io.github.dshelemonchak.markupresume.resume.content.Section;
import io.github.dshelemonchak.markupresume.resume.content.SkillGroup;
import io.github.dshelemonchak.markupresume.resume.content.Skills;
import io.github.dshelemonchak.markupresume.resume.content.Summary;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

/**
 * Maps a pre-ADR-0031 standalone HTML CV document into the {@link ResumeContent} JSON shape, for the one-time
 * Flyway migration. Deterministic because the markup it reads was already constrained by {@code MarkupCheck};
 * anything it cannot recognize throws {@link HtmlToJsonMigrationException} rather than guessing.
 */
public final class HtmlToJsonMigration {

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern DATE_RANGE = Pattern.compile("^(.*?) - (.*)$");

    private HtmlToJsonMigration() {}

    public static ResumeContent map(String html) {
        Document document = Jsoup.parse(html);

        String title = requiredText(document.selectFirst("head > title"), "the <title> element");
        String template = readTemplate(document);

        Element page = document.selectFirst("body > main.resume-page");
        if (page == null) {
            throw new HtmlToJsonMigrationException("Missing <main class=\"resume-page\"> in <body>.");
        }
        Element header = requiredElement(page.selectFirst("> header.resume-header"), "the header");
        String name = requiredText(header.selectFirst("> h1.resume-name"), "the person's name");
        String headline = textOrNull(header.selectFirst("> p.resume-headline"));

        Section summary =
                mapSummary(requiredElement(page.selectFirst("> section.resume-summary"), "the summary section"));

        Element columns = requiredElement(page.selectFirst("> div.resume-columns"), "the columns wrapper");
        Element sidebar = requiredElement(columns.selectFirst("> aside.resume-sidebar"), "the sidebar");
        Element main = requiredElement(columns.selectFirst("> div.resume-main"), "the main column");

        List<Contact> contacts = null;
        List<Section> sections = new ArrayList<>();
        sections.add(summary);
        for (Element child : sidebar.children()) {
            if (child.hasClass("resume-contacts")) {
                contacts = mapContacts(child);
            } else if (child.hasClass("resume-skills")) {
                sections.add(mapSkills(child));
            } else if (child.hasClass("resume-education")) {
                sections.add(mapEducation(child));
            } else if (child.hasClass("resume-languages")) {
                sections.add(mapLanguages(child));
            } else {
                throw unrecognizedSection(child);
            }
        }
        if (contacts == null) {
            throw new HtmlToJsonMigrationException("Missing the contacts section.");
        }
        for (Element child : main.children()) {
            if (child.hasClass("resume-experience")) {
                sections.add(mapExperience(child));
            } else if (child.hasClass("resume-projects")) {
                sections.add(mapProjects(child));
            } else {
                throw unrecognizedSection(child);
            }
        }

        Person person = new Person(name, headline, contacts);
        return new ResumeContent(title, template, person, sections);
    }

    private static String readTemplate(Document document) {
        Element meta = document.selectFirst("head > meta[name=resume:template]");
        if (meta == null) {
            throw new HtmlToJsonMigrationException("Missing <meta name=\"resume:template\">.");
        }
        String content = meta.attr("content").strip();
        if (content.isEmpty()) {
            throw new HtmlToJsonMigrationException("<meta name=\"resume:template\"> has no content.");
        }
        String name = content.split("@", 2)[0];
        return name.equals("dev-classic") ? "classic" : name;
    }

    private static Section mapSummary(Element section) {
        String title = requiredText(section.selectFirst("> h2.resume-summary-header"), "the summary heading");
        List<String> paragraphs = section.select("> p").stream()
                .map(HtmlToJsonMigration::richText)
                .toList();
        return new Summary(title, paragraphs);
    }

    private static List<Contact> mapContacts(Element section) {
        List<Contact> contacts = new ArrayList<>();
        for (Element item : section.select("> ul.resume-contact-list > li.resume-contact")) {
            contacts.add(mapContact(item));
        }
        return contacts;
    }

    private static Contact mapContact(Element item) {
        String kindClass = item.classNames().stream()
                .filter(className -> className.startsWith("resume-contact-"))
                .findFirst()
                .orElseThrow(() -> new HtmlToJsonMigrationException(
                        "A contact <li class=\"" + item.className() + "\"> carries no resume-contact-<kind> class."));
        String kindName = kindClass.substring("resume-contact-".length()).toUpperCase();
        ContactKind kind;
        try {
            kind = ContactKind.valueOf(kindName);
        } catch (IllegalArgumentException exception) {
            throw new HtmlToJsonMigrationException("Unknown contact kind \"" + kindName + "\".");
        }
        Element link = item.selectFirst("> a");
        String label = link != null ? link.text() : item.text();
        String href = link != null ? link.attr("href") : null;
        return new Contact(kind, label, href);
    }

    private static Section mapSkills(Element section) {
        String title = requiredText(section.selectFirst("> h2.resume-skills-header"), "the skills heading");
        List<SkillGroup> groups = new ArrayList<>();
        for (Element group : section.select("> div.resume-skill-group")) {
            String heading = requiredText(group.selectFirst("> h3"), "a skill group heading");
            List<String> skills = group.select("> ul.resume-skill-list > li").stream()
                    .map(HtmlToJsonMigration::richText)
                    .toList();
            groups.add(new SkillGroup(heading, skills));
        }
        return new Skills(title, groups);
    }

    private static Section mapEducation(Element section) {
        String title = requiredText(section.selectFirst("> h2.resume-education-header"), "the education heading");
        List<School> schools = new ArrayList<>();
        for (Element school : section.select("> article.resume-school")) {
            String name = requiredText(school.selectFirst("> h3.resume-school-name"), "a school name");
            List<Degree> degrees = new ArrayList<>();
            for (Element degree : school.select("> div.resume-degree")) {
                String[] dates =
                        parseDates(requiredElement(degree.selectFirst("> p.resume-dates"), "a degree's dates"));
                String degreeName = requiredText(degree.selectFirst("> p.resume-degree-name"), "a degree name");
                degrees.add(new Degree(dates[0], dates[1], degreeName));
            }
            schools.add(new School(name, degrees));
        }
        return new Education(title, schools);
    }

    private static Section mapLanguages(Element section) {
        String title = requiredText(section.selectFirst("> h2.resume-languages-header"), "the languages heading");
        List<String> items = section.select("> ul.resume-language-list > li").stream()
                .map(Element::text)
                .toList();
        return new Languages(title, items);
    }

    private static Section mapExperience(Element section) {
        String title = requiredText(section.selectFirst("> h2.resume-experience-header"), "the experience heading");
        return new Experience(title, mapEmployers(section));
    }

    private static Section mapProjects(Element section) {
        String title = requiredText(section.selectFirst("> h2.resume-projects-header"), "the projects heading");
        return new Projects(title, mapEmployers(section));
    }

    private static List<Employer> mapEmployers(Element section) {
        List<Employer> employers = new ArrayList<>();
        for (Element article : section.select("> article.resume-employer")) {
            Element employerHeader =
                    requiredElement(article.selectFirst("> div.resume-employer-header"), "an employer header");
            String name = requiredText(employerHeader.selectFirst("> h3.resume-employer-name"), "an employer name");
            String[] dates =
                    parseDates(requiredElement(employerHeader.selectFirst("> p.resume-dates"), "an employer's dates"));
            List<Project> projects = article.select("> div.resume-project").stream()
                    .map(project -> mapProject(project, dates))
                    .toList();
            employers.add(new Employer(name, dates[0], dates[1], projects));
        }
        return employers;
    }

    private static Project mapProject(Element project, String[] employerDates) {
        Element projectHeader = requiredElement(project.selectFirst("> div.resume-project-header"), "a project header");
        Element datesElement = projectHeader.selectFirst("> p.resume-dates");
        String fromDate = employerDates[0];
        String toDate = employerDates[1];
        if (datesElement != null) {
            String[] dates = parseDates(datesElement);
            fromDate = dates[0];
            toDate = dates[1];
        }
        String role = requiredText(projectHeader.selectFirst("> h4.resume-role"), "a project role");
        String domain = textOrNull(projectHeader.selectFirst("> p.resume-domain"));
        List<String> achievements = project.select("> ul.resume-achievements > li").stream()
                .map(HtmlToJsonMigration::richText)
                .toList();
        return new Project(fromDate, toDate, role, domain, achievements, null);
    }

    private static String[] parseDates(Element datesElement) {
        String text = datesElement.text();
        var matcher = DATE_RANGE.matcher(text);
        if (!matcher.matches()) {
            throw new HtmlToJsonMigrationException("Dates \"" + text + "\" must look like \"<from> - <to>\".");
        }
        String toDate = matcher.group(2);
        return new String[] {matcher.group(1), "Present".equals(toDate) ? null : toDate};
    }

    private static HtmlToJsonMigrationException unrecognizedSection(Element child) {
        return new HtmlToJsonMigrationException(
                "Unrecognized section <" + child.tagName() + " class=\"" + child.className() + "\">.");
    }

    private static Element requiredElement(Element element, String what) {
        if (element == null) {
            throw new HtmlToJsonMigrationException("Missing " + what + ".");
        }
        return element;
    }

    private static String requiredText(Element element, String what) {
        requiredElement(element, what);
        String text = element.text();
        if (text.isBlank()) {
            throw new HtmlToJsonMigrationException("Missing " + what + ".");
        }
        return text;
    }

    private static String textOrNull(Element element) {
        return element == null ? null : element.text();
    }

    private static String richText(Element element) {
        StringBuilder builder = new StringBuilder();
        appendRichText(element, builder);
        return WHITESPACE.matcher(builder).replaceAll(" ").strip();
    }

    private static void appendRichText(Node node, StringBuilder builder) {
        for (Node child : node.childNodes()) {
            if (child instanceof TextNode textNode) {
                builder.append(textNode.getWholeText());
            } else if (child instanceof Element element && element.normalName().equals("strong")) {
                builder.append("**");
                appendRichText(element, builder);
                builder.append("**");
            } else if (child instanceof Element element) {
                appendRichText(element, builder);
            }
        }
    }
}
