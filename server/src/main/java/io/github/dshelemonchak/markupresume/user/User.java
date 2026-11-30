package io.github.dshelemonchak.markupresume.user;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/** A person who signed in; the name comes from the identity provider and may be missing. Written by the Node app. */
@Entity
@Table(name = "users")
public class User {

    @Id
    private UUID id;

    private String name;

    protected User() {}

    public User(UUID id, String name) {
        this.id = id;
        this.name = name;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
