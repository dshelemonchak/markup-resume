package io.github.dshelemonchak.markupresume.resume.content;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record Projects(@NotBlank String title, @NotNull List<@NotNull @Valid Employer> items) implements Section {}
