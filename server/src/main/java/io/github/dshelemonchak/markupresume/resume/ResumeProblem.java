package io.github.dshelemonchak.markupresume.resume;

import com.fasterxml.jackson.annotation.JsonValue;

public record ResumeProblem(String path, Code code, String message) {

    public enum Code {
        REQUIRED("required"),
        LINK_NOT_ALLOWED("link-not-allowed"),
        SECTION_NOT_ACCEPTED("section-not-accepted"),
        UNKNOWN_TEMPLATE("unknown-template"),
        MALFORMED("malformed");

        private final String wireName;

        Code(String wireName) {
            this.wireName = wireName;
        }

        @JsonValue
        public String wireName() {
            return wireName;
        }
    }
}
