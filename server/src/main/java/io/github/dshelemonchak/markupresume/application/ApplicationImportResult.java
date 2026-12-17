package io.github.dshelemonchak.markupresume.application;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.List;

public sealed interface ApplicationImportResult {

    record Rejected(List<String> problems) implements ApplicationImportResult {}

    record Processed(List<Row> rows) implements ApplicationImportResult {}

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    record Row(int row, Outcome outcome, String id, List<ApplicationView> existing, ApplicationDraft submitted) {}

    enum Outcome {
        CREATED("created"),
        UNCHANGED("unchanged"),
        CONFLICT("conflict"),
        AMBIGUOUS("ambiguous"),
        UPDATED("updated"),
        SKIPPED("skipped");

        private final String wireName;

        Outcome(String wireName) {
            this.wireName = wireName;
        }

        @JsonValue
        public String wireName() {
            return wireName;
        }
    }
}
