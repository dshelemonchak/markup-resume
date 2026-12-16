package io.github.dshelemonchak.markupresume.resume.content;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record Person(
        @NotBlank String name,
        String headline,
        @NotNull @Valid List<Contact> contacts) {}
