package io.github.dshelemonchak.markupresume.resume.content;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record Summary(@NotBlank String title, @NotNull List<@NotNull String> paragraphs) implements Section {}
