package io.github.dshelemonchak.markupresume.resume.content;

import jakarta.validation.constraints.NotBlank;

public record Degree(
        @NotBlank String fromDate, String toDate, @NotBlank String degreeName) {}
