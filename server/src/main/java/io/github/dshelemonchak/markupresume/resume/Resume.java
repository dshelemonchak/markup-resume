package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * One CV of one owner, addressed by its slug (ADR-0025). Revisions are only ever added, and the CV points at the
 * one that is current.
 */
@Entity
@Table(name = "resumes")
public class Resume {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private User owner;

    private String slug;

    private String title;

    /** Written through {@link #currentRevisionId}: through the association Hibernate writes null first. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_revision_id", insertable = false, updatable = false)
    private ResumeRevision currentRevision;

    @Column(name = "current_revision_id")
    private UUID currentRevisionId;

    @Column(name = "pinned_at")
    private Instant pinnedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    protected Resume() {}

    public Resume(User owner, String slug, String title, Instant updatedAt) {
        this.id = UUID.randomUUID();
        this.owner = owner;
        this.slug = slug;
        this.title = title;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getSlug() {
        return slug;
    }

    public String getTitle() {
        return title;
    }

    public ResumeRevision getCurrentRevision() {
        return currentRevision;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** Pinning only orders the owner's list; the moment it happened is of no interest outside. */
    public boolean isPinned() {
        return pinnedAt != null;
    }

    public void takeAsCurrent(ResumeRevision revision, String title, Instant now) {
        this.currentRevision = revision;
        this.currentRevisionId = revision.getId();
        this.title = title;
        this.updatedAt = now;
    }

    public boolean togglePinned(Instant now) {
        pinnedAt = pinnedAt == null ? now : null;
        return pinnedAt != null;
    }
}
