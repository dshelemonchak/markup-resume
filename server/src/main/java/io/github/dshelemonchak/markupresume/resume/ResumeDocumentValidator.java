package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.template.MarkupSchema;
import io.github.dshelemonchak.markupresume.template.MetaTags;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.template.TemplateRef;
import io.github.dshelemonchak.markupresume.template.TemplateStyles;
import io.github.dshelemonchak.markupresume.template.TemplateStylesResult;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Component;

/**
 * The one way in for a CV document, whatever sent it (ADR-0024). The template styles are put in, the result is
 * parsed once, and that one parse gives both the tree the checks look at and the canonical HTML that comes back:
 * what is checked is exactly what gets stored and rendered. Dangerous markup is rejected, never stripped, so
 * whoever sent the document learns what to fix.
 */
@Component
public class ResumeDocumentValidator {

    private static final Pattern DOCTYPE_AT_START = Pattern.compile("^\\s*<!doctype html\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern HTML_CLOSE_AT_END = Pattern.compile("</html>\\s*$", Pattern.CASE_INSENSITIVE);

    private final TemplateStyles templateStyles;
    private final TemplateLibrary templateLibrary;

    ResumeDocumentValidator(TemplateStyles templateStyles, TemplateLibrary templateLibrary) {
        this.templateStyles = templateStyles;
        this.templateLibrary = templateLibrary;
    }

    public ResumeDocumentValidation validate(String html) {
        List<String> problems = new ArrayList<>(checkDocumentBasics(html));
        TemplateStylesResult styled = templateStyles.styled(html, TemplateVariant.VISUAL);
        if (styled instanceof TemplateStylesResult.Problem(String problem)) {
            problems.add(problem);
        }
        Optional<String> ref = MetaTags.read(html, "resume:template");
        Optional<TemplateRef> template = ref.flatMap(TemplateRef::parse);
        if (!problems.isEmpty()
                || !(styled instanceof TemplateStylesResult.Styled(String styledHtml))
                || template.isEmpty()) {
            return new ResumeDocumentValidation.Invalid(problems);
        }

        Document parsed = parse(styledHtml);
        Optional<MarkupSchema> schema = ref.flatMap(templateLibrary::schema);
        schema.ifPresent(markup -> problems.addAll(MarkupCheck.problemsAgainstSchema(parsed, markup)));
        if (!problems.isEmpty()) {
            return new ResumeDocumentValidation.Invalid(problems);
        }
        // The canonical form of the very tree that passed the checks.
        return new ResumeDocumentValidation.Valid(parsed.outerHtml(), template.get());
    }

    /**
     * The checks on the document as it was sent. The main risk is a truncated rewrite (ADR-0003), hence the checks
     * at both ends.
     */
    private static List<String> checkDocumentBasics(String html) {
        List<String> problems = new ArrayList<>();
        if (!DOCTYPE_AT_START.matcher(html).find()) {
            problems.add("The document must start with <!doctype html>.");
        }
        if (!HTML_CLOSE_AT_END.matcher(html).find()) {
            problems.add("The document must end with </html>; it may have been cut off.");
        }
        if (MetaTags.read(html, "resume:title").isEmpty()) {
            problems.add("The document must keep <meta name=\"resume:title\" content=\"…\"> with a non-empty title.");
        }
        if (MetaTags.read(html, "resume:template").isEmpty()) {
            problems.add("The document must name its template in <meta name=\"resume:template\" content=\"…\">.");
        }
        return problems;
    }

    /**
     * The tree a browser would build from the document, serialized back as it was parsed: jsoup follows the HTML
     * standard, so a misplaced or unclosed tag ends up where Chrome would put it and the checks see what renders.
     */
    private static Document parse(String html) {
        Document document = Jsoup.parse(html);
        document.outputSettings().prettyPrint(false);
        return document;
    }
}
