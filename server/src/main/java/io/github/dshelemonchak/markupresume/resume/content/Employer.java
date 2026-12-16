package io.github.dshelemonchak.markupresume.resume.content;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record Employer(
        @NotBlank String name,
        @NotBlank String fromDate,
        String toDate,
        @NotNull List<@NotNull @Valid Project> projects) {}
