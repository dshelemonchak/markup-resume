package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.resume.content.Contact;
import io.github.dshelemonchak.markupresume.resume.content.ContactKind;
import io.github.dshelemonchak.markupresume.resume.content.Education;
import io.github.dshelemonchak.markupresume.resume.content.Experience;
import io.github.dshelemonchak.markupresume.resume.content.Languages;
import io.github.dshelemonchak.markupresume.resume.content.Person;
import io.github.dshelemonchak.markupresume.resume.content.Projects;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContentMapper;
import io.github.dshelemonchak.markupresume.resume.content.Section;
import io.github.dshelemonchak.markupresume.resume.content.Skills;
import io.github.dshelemonchak.markupresume.resume.content.Summary;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.template.TemplateRef;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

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
            return new ResumeDocumentValidation.Invalid(List.of(notTheExpectedShape(failure)));
        }
        if (content == null) {
            return new ResumeDocumentValidation.Invalid(List.of(nullContent()));
        }
        Optional<ResumeProblem> nulCharacter = problemWithANulCharacter(content);
        if (nulCharacter.isPresent()) {
            return new ResumeDocumentValidation.Invalid(List.of(nulCharacter.get()));
        }
        List<ResumeProblem> problems = new ArrayList<>(problemsAgainstRecords(content, violation -> true));
        if (!problems.isEmpty()) {
            return new ResumeDocumentValidation.Invalid(problems);
        }
        Optional<TemplateRef> template = templateLibrary.latest(content.template());
        if (template.isEmpty()) {
            return new ResumeDocumentValidation.Invalid(List.of(unknownTemplate(content.template())));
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

    public ResumeDraftCheck checkDraft(String json) {
        ResumeContent content;
        try {
            content = ResumeContentMapper.JSON.readValue(json, ResumeContent.class);
        } catch (JacksonException failure) {
            return new ResumeDraftCheck.Invalid(List.of(notTheExpectedShape(failure)));
        }
        if (content == null) {
            return new ResumeDraftCheck.Invalid(List.of(nullContent()));
        }
        Optional<ResumeProblem> nulCharacter = problemWithANulCharacter(content);
        if (nulCharacter.isPresent()) {
            return new ResumeDraftCheck.Invalid(List.of(nulCharacter.get()));
        }
        List<ResumeProblem> problems = problemsAgainstRecords(
                content, violation -> !(violation.getConstraintDescriptor().getAnnotation() instanceof NotBlank));
        if (!problems.isEmpty()) {
            return new ResumeDraftCheck.Invalid(problems);
        }
        if (templateLibrary.latest(content.template()).isEmpty()) {
            return new ResumeDraftCheck.Invalid(List.of(unknownTemplate(content.template())));
        }
        List<String> allowedSections =
                templateLibrary.sections(content.template()).orElse(List.of());
        Person person = content.person();
        return new ResumeDraftCheck.Renderable(new ResumeContent(
                content.title(),
                content.template(),
                new Person(
                        person.name(),
                        person.headline(),
                        person.contacts().stream()
                                .map(ResumeDocumentValidator::withoutADisallowedLink)
                                .toList()),
                content.sections().stream()
                        .filter(section -> allowedSections.contains(typeOf(section)))
                        .toList()));
    }

    private static Optional<ResumeProblem> problemWithANulCharacter(ResumeContent content) {
        return pathToANulCharacter(ResumeContentMapper.JSON.valueToTree(content), "")
                .map(path -> new ResumeProblem(
                        path, ResumeProblem.Code.MALFORMED, path + ": the NUL character (U+0000) is not allowed."));
    }

    private static Optional<String> pathToANulCharacter(JsonNode node, String path) {
        if (node.isString()) {
            return Optional.of(path).filter(found -> node.stringValue().indexOf(0) >= 0);
        }
        if (node.isArray()) {
            return IntStream.range(0, node.size())
                    .mapToObj(index -> pathToANulCharacter(node.get(index), path + "[" + index + "]"))
                    .flatMap(Optional::stream)
                    .findFirst();
        }
        return node.properties().stream()
                .map(field -> pathToANulCharacter(
                        field.getValue(), path.isEmpty() ? field.getKey() : path + "." + field.getKey()))
                .flatMap(Optional::stream)
                .findFirst();
    }

    private static ResumeProblem notTheExpectedShape(JacksonException failure) {
        return malformed("The content is not a CV in the expected JSON shape: " + failure.getOriginalMessage());
    }

    private static ResumeProblem nullContent() {
        return malformed("The content must be a JSON object, not null.");
    }

    private static ResumeProblem malformed(String message) {
        return new ResumeProblem(null, ResumeProblem.Code.MALFORMED, message);
    }

    private ResumeProblem unknownTemplate(String name) {
        return new ResumeProblem(
                "template",
                ResumeProblem.Code.UNKNOWN_TEMPLATE,
                "Unknown template \"" + name + "\"; use one of: " + String.join(", ", templateLibrary.names()) + ".");
    }

    private static Contact withoutADisallowedLink(Contact contact) {
        boolean allowed = contact.href() == null
                || contact.kind() != ContactKind.LOCATION && hasAllowedScheme(contact.kind(), contact.href());
        return allowed ? contact : new Contact(contact.kind(), contact.label(), null);
    }

    private static List<ResumeProblem> problemsAgainstRecords(
            ResumeContent content, Predicate<ConstraintViolation<ResumeContent>> counted) {
        return BEAN_VALIDATOR.validate(content).stream()
                .filter(counted)
                .map(violation -> new ResumeProblem(
                        violation.getPropertyPath().toString().replace(".<list element>", ""),
                        ResumeProblem.Code.REQUIRED,
                        violation.getPropertyPath() + " " + violation.getMessage() + "."))
                .sorted(Comparator.comparing(ResumeProblem::message))
                .toList();
    }

    private static List<ResumeProblem> problemsAgainstTemplate(
            ResumeContent content, String templateName, List<String> allowedSections) {
        List<ResumeProblem> problems = new ArrayList<>();
        for (int index = 0; index < content.sections().size(); index++) {
            String type = typeOf(content.sections().get(index));
            if (!allowedSections.contains(type)) {
                String path = "sections[" + index + "]";
                problems.add(new ResumeProblem(
                        path,
                        ResumeProblem.Code.SECTION_NOT_ACCEPTED,
                        path + ": the template \"" + templateName + "\" has no \"" + type + "\" section; it accepts "
                                + String.join(", ", allowedSections) + "."));
            }
        }
        return problems;
    }

    private static List<ResumeProblem> problemsInContactLinks(List<Contact> contacts) {
        List<ResumeProblem> problems = new ArrayList<>();
        for (int index = 0; index < contacts.size(); index++) {
            Contact contact = contacts.get(index);
            String where = "person.contacts[" + index + "].href";
            if (contact.kind() == ContactKind.LOCATION) {
                if (contact.href() != null) {
                    problems.add(linkNotAllowed(where, "a location has no link"));
                }
            } else if (contact.href() != null && !hasAllowedScheme(contact.kind(), contact.href())) {
                problems.add(linkNotAllowed(where, allowedSchemes(contact.kind())));
            }
        }
        return problems;
    }

    private static ResumeProblem linkNotAllowed(String path, String reason) {
        return new ResumeProblem(path, ResumeProblem.Code.LINK_NOT_ALLOWED, path + ": " + reason + ".");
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
