package io.github.dshelemonchak.markupresume.application;

import java.util.Arrays;
import java.util.Optional;

enum ApplicationResolutionAction {
    UPDATE("update"),
    SKIP("skip"),
    CREATE_ANYWAY("createAnyway");

    private final String wireName;

    ApplicationResolutionAction(String wireName) {
        this.wireName = wireName;
    }

    static Optional<ApplicationResolutionAction> parse(String wireName) {
        return Arrays.stream(values())
                .filter(action -> action.wireName.equals(wireName))
                .findFirst();
    }
}
