package io.github.dshelemonchak.markupresume.resume.content;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record Education(
        @NotBlank String title, @NotNull @Valid List<School> items) implements Section {}
