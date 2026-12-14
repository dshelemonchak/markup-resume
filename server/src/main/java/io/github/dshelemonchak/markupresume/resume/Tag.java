package io.github.dshelemonchak.markupresume.resume;

import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

public enum Tag {
    ANGULAR,
    REACT,
    FRONTEND,
    FULLSTACK,
    JAVA;

    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<Tag> parse(String label) {
        return Stream.of(values()).filter(tag -> tag.label().equals(label)).findFirst();
    }
}
