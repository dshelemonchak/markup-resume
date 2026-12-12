package io.github.dshelemonchak.markupresume.template;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Putting a template's CSS into a CV document, and the copy of it that the ATS version shows (ADR-0005). */
@Component
public class TemplateStyles {

    /**
     * Sidebar sections that the ATS version moves after the main column: with years of experience, a reader expects
     * the experience right after the skills. They hold no nested {@code <section>}, so the first one closes each.
     */
    private static final List<Pattern> ATS_LAST_SECTIONS = List.of(
            Pattern.compile("[ \t]*<section class=\"resume-education\">[\\s\\S]*?</section>[ \t]*\r?\n?"),
            Pattern.compile("[ \t]*<section class=\"resume-languages\">[\\s\\S]*?</section>[ \t]*\r?\n?"));

    private static final Pattern LIBRARY_STYLE = Pattern.compile(
            "[ \t]*<style\\b[^>]*\\bid\\s*=\\s*[\"']resume-lib[\"'][^>]*>[\\s\\S]*?</style>[ \t]*\r?\n?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern HEAD_CLOSE = Pattern.compile("([ \t]*)</head>", Pattern.CASE_INSENSITIVE);
    private static final Pattern SKILL_LIST = Pattern.compile("<ul class=\"resume-skill-list\">[\\s\\S]*?</ul>");
    private static final Pattern SKILL_GROUP_TITLE =
            Pattern.compile("(<div class=\"resume-skill-group\">\\s*<h3\\b[^>]*>[\\s\\S]*?)(</h3>)");
    private static final Pattern SKILL_ITEM_END = Pattern.compile("</li>\\s*(?=<li>)");
    private static final String SECTION_CLOSE = "</section>";

    private final TemplateLibrary templateLibrary;

    public TemplateStyles(TemplateLibrary templateLibrary) {
        this.templateLibrary = templateLibrary;
    }

    /**
     * Puts the CSS of the document's template into {@code <style id="resume-lib">}, replacing whatever was there:
     * the block is owned by Markup Résumé, not by the sender (ADR-0006). A document that names no template is
     * returned as it is. The ATS variant restyles a stored document for showing it as ATS; it is never stored.
     */
    public TemplateStylesResult styled(String html, TemplateVariant variant) {
        Optional<String> ref = MetaTags.read(html, "resume:template");
        if (ref.isEmpty()) {
            return new TemplateStylesResult.Styled(html);
        }
        Optional<String> css = templateLibrary.styles(ref.get(), variant);
        if (css.isEmpty()) {
            return new TemplateStylesResult.Problem(noStyles(ref.get(), variant));
        }
        String withoutStyles = LIBRARY_STYLE.matcher(html).replaceAll("");
        Matcher head = HEAD_CLOSE.matcher(withoutStyles);
        if (!head.find()) {
            return new TemplateStylesResult.Problem("The document must have a <head> for the template styles.");
        }
        String indent = head.group(1);
        String block = indent + "  <style id=\"resume-lib\" data-resume-lib=\"" + ref.get() + "\">\n"
                + css.get().stripTrailing() + "\n" + indent + "  </style>\n";
        String styled = withoutStyles.substring(0, head.start()) + block + withoutStyles.substring(head.start());
        return new TemplateStylesResult.Styled(variant == TemplateVariant.ATS ? asAtsCopy(styled) : styled);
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
    private static String asAtsCopy(String html) {
        return withSkillGroupColons(withSkillCommas(inAtsOrder(html)));
    }

    /**
     * Each skill group's title ends with a colon ("Frontend: Angular, RxJS"), in the markup for the same reason as
     * the commas.
     */
    private static String withSkillGroupColons(String html) {
        return SKILL_GROUP_TITLE.matcher(html).replaceAll("$1:$2");
    }

    /**
     * Each skill list as one comma-separated line, which parsers read as text rather than a table. The commas go
     * into the markup, not into CSS, so the PDF check finds in the page's text exactly what the PDF holds. A space
     * follows each comma even when the items were written without whitespace between them, or the PDF joins the
     * words.
     */
    private static String withSkillCommas(String html) {
        return SKILL_LIST
                .matcher(html)
                .replaceAll(list -> Matcher.quoteReplacement(
                        SKILL_ITEM_END.matcher(list.group()).replaceAll(",</li> ")));
    }

    /**
     * The ATS version's reading order: contacts and skills, the experience (and open source), then education and
     * languages. In one column the page shows the document's order, so the sections are moved in the markup, not by
     * CSS. Only the shown copy changes, never the stored document.
     */
    private static String inAtsOrder(String html) {
        String rest = html;
        List<String> moved = new ArrayList<>();
        for (Pattern section : ATS_LAST_SECTIONS) {
            Matcher found = section.matcher(rest);
            if (found.find()) {
                moved.add(found.group());
                rest = rest.substring(0, found.start()) + rest.substring(found.end());
            }
        }
        // The main column comes after the sidebar, so the last section left is the last one of the main column.
        int end = rest.lastIndexOf(SECTION_CLOSE);
        if (moved.isEmpty() || end == -1) {
            return html;
        }
        int at = end + SECTION_CLOSE.length();
        return rest.substring(0, at) + "\n" + withoutLastNewline(String.join("", moved)) + rest.substring(at);
    }

    private static String withoutLastNewline(String text) {
        if (text.endsWith("\n")) {
            return text.substring(0, text.length() - 1);
        }
        return text;
    }
}
