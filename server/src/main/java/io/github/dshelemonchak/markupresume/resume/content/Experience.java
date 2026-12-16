package io.github.dshelemonchak.markupresume.resume.content;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record Experience(
        @NotBlank String title, @NotNull @Valid List<Employer> items) implements Section {}
