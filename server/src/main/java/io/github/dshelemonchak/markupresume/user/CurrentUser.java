package io.github.dshelemonchak.markupresume.user;

import java.util.UUID;

/** The signed-in user of a request, as the security context carries it: a copy, not the JPA entity. */
public record CurrentUser(UUID id, String name) {

    public static CurrentUser of(User user) {
        return new CurrentUser(user.getId(), user.getName());
    }
}
