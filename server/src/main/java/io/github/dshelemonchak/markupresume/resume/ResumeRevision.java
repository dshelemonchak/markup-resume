package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.template.TemplateRef;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;

/**
 * One revision of a CV: the document as it was saved, numbered from 1 within its CV, and the revision it was
 * built on. Revisions are only ever added, never changed, so the user can always go back (ADR-0025).
 */
@Entity
@Table(name = "resume_revisions")
public class ResumeRevision {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resume_id")
    private Resume resume;

    private int number;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "based_on_id")
    private ResumeRevision basedOn;

    /** The Postgres enum revision_author spells its labels in lower case, hence the two transformations. */
    @Enumerated(EnumType.STRING)
    @ColumnTransformer(read = "upper(author::text)", write = "lower(?)::revision_author")
    private RevisionAuthor author;

    /** Writing is the only kind so far: restoring an older revision is still the Node app's. */
    @ColumnTransformer(write = "?::revision_kind")
    private String kind = "write";

    private String html;

    @Column(name = "template_name")
    private String templateName;

    @Column(name = "template_version")
    private String templateVersion;

    protected ResumeRevision() {}

    public ResumeRevision(
            Resume resume,
            int number,
            ResumeRevision basedOn,
            RevisionAuthor author,
            String html,
            TemplateRef template) {
        this.id = UUID.randomUUID();
        this.resume = resume;
        this.number = number;
        this.basedOn = basedOn;
        this.author = author;
        this.html = html;
        this.templateName = template.name();
        this.templateVersion = template.version();
    }

    public UUID getId() {
        return id;
    }

    public Resume getResume() {
        return resume;
    }

    public int getNumber() {
        return number;
    }

    public String getHtml() {
        return html;
    }
}
