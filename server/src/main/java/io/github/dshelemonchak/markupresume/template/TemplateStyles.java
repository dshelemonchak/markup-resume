package io.github.dshelemonchak.markupresume.template;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jsoup.Jsoup;
import org.jsoup.nodes.DataNode;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.springframework.stereotype.Component;

/** Putting a template's CSS into a CV document, and the copy of it that the ATS version shows (ADR-0005). */
@Component
public class TemplateStyles {

    /**
     * Sidebar sections that the ATS version moves after the main column: with years of experience, a reader expects
     * the experience right after the skills.
     */
    private static final List<String> ATS_LAST_SECTIONS =
            List.of("section.resume-education", "section.resume-languages");

    private static final String LIBRARY_STYLE_ID = "resume-lib";

    private final TemplateLibrary templateLibrary;

    public TemplateStyles(TemplateLibrary templateLibrary) {
        this.templateLibrary = templateLibrary;
    }

    /**
     * The document with its template's styles, serialized. A document that names no template is returned as it is.
     * The ATS variant restyles a stored document for showing it as ATS; it is never stored.
     */
    public TemplateStylesResult styled(String html, TemplateVariant variant) {
        Document document = Jsoup.parse(html);
        document.outputSettings().prettyPrint(false);
        if (MetaTags.read(document, "resume:template").isEmpty()) {
            return new TemplateStylesResult.Styled(html);
        }
        Optional<String> problem = putStylesInto(document, variant);
        if (problem.isPresent()) {
            return new TemplateStylesResult.Problem(problem.get());
        }
        if (variant == TemplateVariant.ATS) {
            restyleAsAtsCopy(document);
        }
        return new TemplateStylesResult.Styled(document.outerHtml());
    }

    /**
     * Puts the CSS of the document's template into {@code <style id="resume-lib">} at the end of the head, replacing
     * whatever was there: the block is owned by Markup Résumé, not by the sender (ADR-0006). A document that names no
     * template is left as it is. The result is the problem that kept the styles out, if any.
     */
    public Optional<String> putStylesInto(Document document, TemplateVariant variant) {
        Optional<String> ref = MetaTags.read(document, "resume:template");
        if (ref.isEmpty()) {
            return Optional.empty();
        }
        Optional<String> css = templateLibrary.styles(ref.get(), variant);
        if (css.isEmpty()) {
            return Optional.of(noStyles(ref.get(), variant));
        }
        document.head().children().stream()
                .filter(element -> element.normalName().equals("style")
                        && element.attr("id").equals(LIBRARY_STYLE_ID))
                .toList()
                .forEach(Element::remove);
        document.head()
                .appendElement("style")
                .attr("id", LIBRARY_STYLE_ID)
                .attr("data-resume-lib", ref.get())
                .appendChild(new DataNode("\n" + css.get().stripTrailing() + "\n"));
        return Optional.empty();
    }

    private String noStyles(String ref, TemplateVariant variant) {
        if (variant == TemplateVariant.ATS
                && templateLibrary.styles(ref, TemplateVariant.VISUAL).isPresent()) {
            return "The template \"" + ref + "\" has no ATS version.";
        }
        String known =
                templateLibrary.refs().stream().map(name -> "\"" + name + "\"").collect(Collectors.joining(", "));
        return "Unknown template \"" + ref + "\" in resume:template; use one of: " + known + ".";
    }

    /** The copy of a document that the ATS version shows: sections in ATS order, skills as text lines. */
    private static void restyleAsAtsCopy(Document document) {
        moveIntoAtsOrder(document);
        putCommasBetweenSkills(document);
        putColonsAfterSkillGroupTitles(document);
    }

    /**
     * Each skill group's title ends with a colon ("Frontend: Angular, RxJS"), in the markup for the same reason as
     * the commas.
     */
    private static void putColonsAfterSkillGroupTitles(Document document) {
        document.select("div.resume-skill-group > h3:first-child").forEach(title -> title.appendText(":"));
    }

    /**
     * Each skill list as one comma-separated line, which parsers read as text rather than a table. The commas go
     * into the markup, not into CSS, so the PDF check finds in the page's text exactly what the PDF holds. A space
     * follows each comma even when the items were written without whitespace between them, or the PDF joins the
     * words.
     */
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

    /**
     * The ATS version's reading order: contacts and skills, the experience (and open source), then education and
     * languages. In one column the page shows the document's order, so the sections are moved in the markup, not by
     * CSS. Only the shown copy changes, never the stored document.
     */
    private static void moveIntoAtsOrder(Document document) {
        List<Element> moved = ATS_LAST_SECTIONS.stream()
                .map(document::selectFirst)
                .filter(Objects::nonNull)
                .toList();
        // The main column comes after the sidebar, so the last section left is the last one of the main column.
        Element lastLeft = document.select("section").stream()
                .filter(section -> moved.stream().noneMatch(movedSection -> isSameOrInside(section, movedSection)))
                .reduce((first, second) -> second)
                .map(TemplateStyles::outermostSection)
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
