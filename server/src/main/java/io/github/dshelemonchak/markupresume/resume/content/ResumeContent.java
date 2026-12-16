package io.github.dshelemonchak.markupresume.resume.content;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record ResumeContent(
        @NotBlank String title,
        @NotBlank String template,
        @NotNull @Valid Person person,
        @NotNull List<@NotNull @Valid Section> sections) {}
