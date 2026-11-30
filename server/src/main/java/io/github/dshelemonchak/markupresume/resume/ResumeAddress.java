package io.github.dshelemonchak.markupresume.resume;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A CV, or one revision of it: "senior-angular" or "senior-angular@13" (ADR-0025). */
public record ResumeAddress(String slug, OptionalInt number) {

    /** A revision of more than nine digits is no address at all, so the number always fits an int. */
    private static final Pattern ADDRESS = Pattern.compile("([^@]+)(?:@([1-9][0-9]{0,8}))?");

    /**
     * Slugs are lower-case words joined by single hyphens, up to 100 characters. Anything else is rejected, which
     * also rules out path tricks such as "../" or absolute paths.
     */
    private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");

    /** The slug and revision of an address, or none when it is not a valid one. */
    public static Optional<ResumeAddress> parse(String value) {
        Matcher address = ADDRESS.matcher(value);
        if (!address.matches() || !isValidSlug(address.group(1))) {
            return Optional.empty();
        }
        String number = address.group(2);
        return Optional.of(new ResumeAddress(
                address.group(1), number == null ? OptionalInt.empty() : OptionalInt.of(Integer.parseInt(number))));
    }

    private static boolean isValidSlug(String slug) {
        return slug.length() <= 100 && SLUG.matcher(slug).matches();
    }
}
