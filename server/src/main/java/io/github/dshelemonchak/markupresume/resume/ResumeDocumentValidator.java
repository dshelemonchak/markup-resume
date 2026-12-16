package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.resume.content.Contact;
import io.github.dshelemonchak.markupresume.resume.content.ContactKind;
import io.github.dshelemonchak.markupresume.resume.content.Education;
import io.github.dshelemonchak.markupresume.resume.content.Experience;
import io.github.dshelemonchak.markupresume.resume.content.Languages;
import io.github.dshelemonchak.markupresume.resume.content.Projects;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContentMapper;
import io.github.dshelemonchak.markupresume.resume.content.Section;
import io.github.dshelemonchak.markupresume.resume.content.Skills;
import io.github.dshelemonchak.markupresume.resume.content.Summary;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.template.TemplateRef;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;

/**
 * The one way in for a CV's content, whatever sent it (ADR-0024, ADR-0031). The JSON is parsed into the content
 * records, checked against them and the template it names, and serialized back canonically: what is checked is
 * exactly what gets stored. A problem is reported, never repaired, so whoever sent the content learns what to fix.
 */
@Component
public class ResumeDocumentValidator {

    private static final Validator BEAN_VALIDATOR =
            Validation.buildDefaultValidatorFactory().getValidator();

    private final TemplateLibrary templateLibrary;

    public ResumeDocumentValidator(TemplateLibrary templateLibrary) {
        this.templateLibrary = templateLibrary;
    }

    public ResumeDocumentValidation validate(String json) {
        ResumeContent content;
        try {
            content = ResumeContentMapper.JSON.readValue(json, ResumeContent.class);
        } catch (JacksonException failure) {
            return new ResumeDocumentValidation.Invalid(
                    List.of("The content is not a CV in the expected JSON shape: " + failure.getOriginalMessage()));
        }
        if (content == null) {
            return new ResumeDocumentValidation.Invalid(List.of("The content must be a JSON object, not null."));
        }
        List<String> problems = new ArrayList<>(problemsAgainstRecords(content));
        if (!problems.isEmpty()) {
            return new ResumeDocumentValidation.Invalid(problems);
        }
        Optional<TemplateRef> template = templateLibrary.latest(content.template());
        if (template.isEmpty()) {
            return new ResumeDocumentValidation.Invalid(List.of("Unknown template \"" + content.template()
                    + "\"; use one of: " + String.join(", ", templateLibrary.names()) + "."));
        }
        problems.addAll(problemsAgainstTemplate(
                content,
                template.get().name(),
                templateLibrary.sections(content.template()).orElse(List.of())));
        problems.addAll(problemsInContactLinks(content.person().contacts()));
        if (!problems.isEmpty()) {
            return new ResumeDocumentValidation.Invalid(problems);
        }
        return new ResumeDocumentValidation.Valid(
                content, ResumeContentMapper.JSON.writeValueAsString(content), template.get());
    }

    private static List<String> problemsAgainstRecords(ResumeContent content) {
        return BEAN_VALIDATOR.validate(content).stream()
                .map(violation -> violation.getPropertyPath() + " " + violation.getMessage() + ".")
                .sorted()
                .toList();
    }

    private static List<String> problemsAgainstTemplate(
            ResumeContent content, String templateName, List<String> allowedSections) {
        List<String> problems = new ArrayList<>();
        for (int index = 0; index < content.sections().size(); index++) {
            String type = typeOf(content.sections().get(index));
            if (!allowedSections.contains(type)) {
                problems.add("sections[" + index + "]: the template \"" + templateName + "\" has no \"" + type
                        + "\" section; it accepts " + String.join(", ", allowedSections) + ".");
            }
        }
        return problems;
    }

    private static List<String> problemsInContactLinks(List<Contact> contacts) {
        List<String> problems = new ArrayList<>();
        for (int index = 0; index < contacts.size(); index++) {
            Contact contact = contacts.get(index);
            String where = "person.contacts[" + index + "].href";
            if (contact.kind() == ContactKind.LOCATION) {
                if (contact.href() != null) {
                    problems.add(where + ": a location has no link.");
                }
            } else if (contact.href() != null && !hasAllowedScheme(contact.kind(), contact.href())) {
                problems.add(where + ": " + allowedSchemes(contact.kind()) + ".");
            }
        }
        return problems;
    }

    private static boolean hasAllowedScheme(ContactKind kind, String href) {
        return switch (kind) {
            case EMAIL -> href.startsWith("mailto:");
            case PHONE -> href.startsWith("tel:");
            default -> href.startsWith("https://") || href.startsWith("http://");
        };
    }

    private static String allowedSchemes(ContactKind kind) {
        return switch (kind) {
            case EMAIL -> "an email link must start with mailto:";
            case PHONE -> "a phone link must start with tel:";
            default -> "a " + kind.name().toLowerCase() + " link must start with https:// or http://";
        };
    }

    private static String typeOf(Section section) {
        return switch (section) {
            case Summary ignored -> "summary";
            case Skills ignored -> "skills";
            case Education ignored -> "education";
            case Experience ignored -> "experience";
            case Projects ignored -> "projects";
            case Languages ignored -> "languages";
        };
    }
}
