package io.github.dshelemonchak.markupresume.template;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * The CSS of the style library's templates (ADR-0006), from the same folders the Node app's @markup-resume/styles
 * reads: {@code templates/<name>/template.css} and, for the ATS version, {@code ats/<name>.css} after it. Files are
 * read on every call, so an edit to a template reaches a running server; a new template needs a new entry in
 * {@code LATEST}.
 */
@Component
public class TemplateLibrary {

    /**
     * The latest version of each template, in the order the error messages list them: the same list as TEMPLATES in
     * packages/styles/src/index.ts, which TemplateLibraryTest checks against the templates themselves.
     */
    private static final List<String> LATEST = List.of("classic@0.0.4", "dev-classic@0.0.2");

    /** A reference as a document names it: "classic@0.0.4". The folder of a template is its name. */
    private static final Pattern REF = Pattern.compile("([\\w-]+)@(\\d+)\\.(\\d+)\\.(\\d+)");

    /** A schema.json explains itself in $comment, which the record does not carry. */
    private static final ObjectMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final Path templatesDir;
    private final Path atsDir;

    public TemplateLibrary(
            @Value("${markup.templates.dir}") String templatesDir,
            @Value("${markup.templates.ats-dir}") String atsDir) {
        this.templatesDir = Path.of(templatesDir);
        this.atsDir = Path.of(atsDir);
    }

    /** The latest version of each template, e.g. "classic@0.0.4": what a new CV names. */
    public List<String> refs() {
        return LATEST;
    }

    /** The template's CSS for the variant, or none when there is no such template or variant. */
    public Optional<String> styles(String ref, TemplateVariant variant) {
        Optional<String> name = nameOf(ref);
        if (name.isEmpty()) {
            return Optional.empty();
        }
        Optional<String> css = read(templatesDir.resolve(name.get()).resolve("template.css"));
        if (css.isEmpty() || variant == TemplateVariant.VISUAL) {
            return css;
        }
        return read(atsDir.resolve(name.get() + ".css")).map(ats -> css.get() + "\n" + ats);
    }

    /** The markup the template accepts, or none when there is no such template. */
    public Optional<MarkupSchema> schema(String ref) {
        return nameOf(ref)
                .flatMap(name -> read(templatesDir.resolve(name).resolve("schema.json")))
                .map(json -> JSON.readValue(json, MarkupSchema.class));
    }

    /**
     * The name of the template whose folder answers this reference. A document that names an earlier version of a
     * template (a stored CV from before a minor or patch change) gets the latest one with the same major version:
     * those changes stay compatible, and a breaking change takes a new major, which leaves the old references
     * unknown. A later version than the latest is unknown too.
     */
    private static Optional<String> nameOf(String ref) {
        Matcher wanted = REF.matcher(ref);
        if (!wanted.matches()) {
            return Optional.empty();
        }
        for (String known : LATEST) {
            Matcher latest = REF.matcher(known);
            if (latest.matches()
                    && latest.group(1).equals(wanted.group(1))
                    && major(latest) == major(wanted)
                    && olderOrSame(wanted, latest)) {
                return Optional.of(wanted.group(1));
            }
        }
        return Optional.empty();
    }

    private static int major(Matcher ref) {
        return Integer.parseInt(ref.group(2));
    }

    private static boolean olderOrSame(Matcher wanted, Matcher latest) {
        int minor = Integer.compare(Integer.parseInt(wanted.group(3)), Integer.parseInt(latest.group(3)));
        int patch = Integer.compare(Integer.parseInt(wanted.group(4)), Integer.parseInt(latest.group(4)));
        return minor < 0 || (minor == 0 && patch <= 0);
    }

    private static Optional<String> read(Path file) {
        try {
            return Optional.of(Files.readString(file, StandardCharsets.UTF_8));
        } catch (NoSuchFileException missing) {
            return Optional.empty();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
