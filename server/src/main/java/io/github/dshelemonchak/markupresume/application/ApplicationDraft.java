package io.github.dshelemonchak.markupresume.application;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApplicationDraft(
        @JsonProperty(required = true) String company,
        @JsonProperty(required = false) String position,
        @JsonProperty(required = false) String vacancyUrl,

        @JsonProperty(required = false)
        @JsonPropertyDescription(
                "Exactly one of: saved, applied, interview, offer, rejected, noReply (default saved). Anything else rejects the call")
        String status,

        @JsonProperty(required = false) @JsonPropertyDescription("yyyy-MM-dd, or MM-dd for the current year")
        String appliedAt,

        @JsonProperty(required = false) String stack,
        @JsonProperty(required = false) String salaryText,
        @JsonProperty(required = false) String employmentNote,
        @JsonProperty(required = false) String nextStep,
        @JsonProperty(required = false) String comment,
        @JsonProperty(required = false) Boolean hasLetter,

        @JsonProperty(required = false) @JsonPropertyDescription("slug@number of an existing CV revision")
        String sentRevision,

        @JsonProperty(required = false) @JsonPropertyDescription("Only for a row answered conflict or ambiguous")
        Resolution resolution) {

    public record Resolution(
            @JsonProperty(required = true)
            @JsonPropertyDescription("Exactly one of: update, skip, createAnyway. Anything else rejects the call")
            String action,

            @JsonProperty(required = false) @JsonPropertyDescription("The stored application's id; required for update")
            String id) {}
}
