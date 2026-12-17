package io.github.dshelemonchak.markupresume.application;

import com.fasterxml.jackson.annotation.JsonValue;

public enum ApplicationStatus {
    SAVED("saved"),
    APPLIED("applied"),
    INTERVIEW("interview"),
    OFFER("offer"),
    REJECTED("rejected"),
    NO_REPLY("noReply");

    private final String wireName;

    ApplicationStatus(String wireName) {
        this.wireName = wireName;
    }

    @JsonValue
    public String wireName() {
        return wireName;
    }
}
