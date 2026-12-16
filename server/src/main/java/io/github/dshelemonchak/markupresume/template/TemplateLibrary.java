package io.github.dshelemonchak.markupresume.template;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The CSS of the style library's templates (ADR-0006), from the same folders the Node app's @markup-resume/styles
 * reads: {@code templates/<name>/template.css} and, for the ATS version, {@code ats/<name>.css} after it. Files are
 * read on every call, so an edit to a template reaches a running server; the list of templates and their versions is
 * read at start.
 */
@Component
public class TemplateLibrary {

    /** The first line of a template's rules.md, which carries the version a release bumps. */
    private static final Pattern RULES_HEADING =
            Pattern.compile("# Template \"([\\w-]+)\" \\(version (\\d+\\.\\d+\\.\\d+)\\)");

    /** A reference as a document names it: "classic@1.0.0". The folder of a template is its name. */
    private static final Pattern REF = Pattern.compile("([\\w-]+)@(\\d+)\\.(\\d+)\\.(\\d+)");

    private static final Pattern SECTIONS_DIRECTIVE = Pattern.compile("<!--/\\*\\s*sections:([^*]*)\\*/-->");

    private final Path templatesDir;
    private final Path atsDir;
    private final List<String> latest;

    public TemplateLibrary(
            @Value("${markup.templates.dir}") String templatesDir,
            @Value("${markup.templates.ats-dir}") String atsDir) {
        this.templatesDir = Path.of(templatesDir);
        this.atsDir = Path.of(atsDir);
        this.latest = latestRefs(this.templatesDir);
    }

    /** The latest version of each template, e.g. "classic@1.0.0": what a new CV names. */
    public List<String> refs() {
        return latest;
    }

    /** The name of each template, e.g. "classic": what Claude asks read_template for. */
    public List<String> names() {
        return latest.stream()
                .map(ref -> ref.substring(0, ref.lastIndexOf('@')))
                .toList();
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

    /**
     * The rules for whoever writes the document (Claude) and an example built by them, for a template's name ("classic")
     * or a reference as a document names it; none for no template.
     */
    public Optional<TemplateGuide> guide(String nameOrRef) {
        Optional<String> name = names().contains(nameOrRef) ? Optional.of(nameOrRef) : nameOf(nameOrRef);
        Optional<Path> dir = name.map(templatesDir::resolve);
        Optional<String> rules = dir.flatMap(folder -> read(folder.resolve("rules.md")));
        Optional<String> example = dir.flatMap(folder -> read(folder.resolve("example.json")));
        return rules.flatMap(text -> example.map(json -> new TemplateGuide(text, json)));
    }

    public Optional<TemplateRef> latest(String name) {
        return latest.stream()
                .map(ref -> TemplateRef.parse(ref).orElseThrow())
                .filter(ref -> ref.name().equals(name))
                .findFirst();
    }

    public Optional<List<String>> sections(String name) {
        if (!names().contains(name)) {
            return Optional.empty();
        }
        return read(templatesDir.resolve(name).resolve("template.html"))
                .map(SECTIONS_DIRECTIVE::matcher)
                .filter(Matcher::find)
                .map(directive -> Arrays.stream(directive.group(1).split(","))
                        .map(String::strip)
                        .filter(type -> !type.isEmpty())
                        .toList());
    }

    /**
     * The name of the template whose folder answers this reference. A document that names an earlier version of a
     * template (a stored CV from before a minor or patch change) gets the latest one with the same major version:
     * those changes stay compatible, and a breaking change takes a new major, which leaves the old references
     * unknown. A later version than the latest is unknown too.
     */
    private Optional<String> nameOf(String ref) {
        Matcher wanted = REF.matcher(ref);
        if (!wanted.matches()) {
            return Optional.empty();
        }
        for (String known : latest) {
            Matcher current = REF.matcher(known);
            if (current.matches()
                    && current.group(1).equals(wanted.group(1))
                    && major(current) == major(wanted)
                    && olderOrSame(wanted, current)) {
                return Optional.of(wanted.group(1));
            }
        }
        return Optional.empty();
    }

    /** Every folder of the templates directory is a template, in the order of its name. */
    private static List<String> latestRefs(Path templatesDir) {
        try (Stream<Path> folders = Files.list(templatesDir)) {
            return folders.filter(Files::isDirectory)
                    .map(TemplateLibrary::refOf)
                    .sorted()
                    .toList();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** "classic@1.0.0" from the heading of the template's rules.md: # Template "classic" (version 1.0.0). */
    private static String refOf(Path folder) {
        String name = folder.getFileName().toString();
        Path rules = folder.resolve("rules.md");
        String heading = read(rules).flatMap(text -> text.lines().findFirst()).orElse("");
        Matcher version = RULES_HEADING.matcher(heading);
        if (!version.matches() || !version.group(1).equals(name)) {
            throw new IllegalStateException(
                    "The first line of " + rules + " must be: # Template \"" + name + "\" (version x.y.z)");
        }
        return name + "@" + version.group(2);
    }

    private static int major(Matcher ref) {
        return Integer.parseInt(ref.group(2));
    }

    private static boolean olderOrSame(Matcher wanted, Matcher current) {
        int minor = Integer.compare(Integer.parseInt(wanted.group(3)), Integer.parseInt(current.group(3)));
        int patch = Integer.compare(Integer.parseInt(wanted.group(4)), Integer.parseInt(current.group(4)));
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
