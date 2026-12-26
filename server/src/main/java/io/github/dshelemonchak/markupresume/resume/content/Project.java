package io.github.dshelemonchak.markupresume.resume.content;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record Project(
        @NotBlank String fromDate,
        String toDate,
        @NotBlank String role,
        String domain,
        @NotNull List<@NotNull String> achievements,
        String stack) {}
