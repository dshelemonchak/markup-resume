package io.github.dshelemonchak.markupresume.resume;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * One revision of a CV: the document as it was saved, numbered from 1 within its CV. Only what showing the
 * document needs is mapped; the rest of the row (author, kind, template, created_at) belongs to the Node app.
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

    private String html;

    protected ResumeRevision() {}

    public ResumeRevision(UUID id, Resume resume, int number, String html) {
        this.id = id;
        this.resume = resume;
        this.number = number;
        this.html = html;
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
