package io.github.dshelemonchak.markupresume.domain.user;

import java.util.UUID;

/** A person who signed in; the name comes from the identity provider and may be missing. */
public record User(UUID id, String name) {}
