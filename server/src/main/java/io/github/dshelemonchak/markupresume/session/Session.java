package io.github.dshelemonchak.markupresume.session;

import io.github.dshelemonchak.markupresume.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * A sign-in session, found by the SHA-256 hash of the token in its cookie (ADR-0027). The Node app creates and
 * deletes sessions; this server only reads them and records activity on them.
 */
@Entity
@Table(name = "sessions")
public class Session {

    @Id
    private UUID id;

    @Column(name = "token_hash")
    private byte[] tokenHash;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    protected Session() {}

    public Session(UUID id, byte[] tokenHash, Instant lastSeenAt, Instant expiresAt, User user) {
        this.id = id;
        this.tokenHash = tokenHash;
        this.lastSeenAt = lastSeenAt;
        this.expiresAt = expiresAt;
        this.user = user;
    }

    public UUID getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    /** Records activity. Inside a transaction this is the whole update: the session is a managed entity. */
    void touch(Instant at) {
        lastSeenAt = at;
    }
}
