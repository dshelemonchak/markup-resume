package io.github.dshelemonchak.markupresume.resume.content;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record Contact(@NotNull ContactKind kind, @NotBlank String label, String href) {}
