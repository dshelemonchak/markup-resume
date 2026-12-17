package io.github.dshelemonchak.markupresume.application;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;

@Entity
@Table(name = "applications")
public class Application {

    @Id
    private UUID id;

    @Column(name = "owner_id")
    private UUID ownerId;

    @Column(name = "resume_id")
    private UUID resumeId;

    @Column(name = "sent_revision_id")
    private UUID sentRevisionId;

    @Column(name = "url")
    private String vacancyUrl;

    @Column(name = "company_name")
    private String companyName;

    @Column(name = "\"position\"")
    private String position;

    @Enumerated(EnumType.STRING)
    @ColumnTransformer(read = "upper(status::text)", write = "lower(?)::application_status")
    private ApplicationStatus status;

    @Column(name = "has_letter")
    private boolean hasLetter;

    @Column(name = "applied_at")
    private Instant appliedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "salary_text")
    private String salaryText;

    @Column(name = "employment_note")
    private String employmentNote;

    private String stack;

    @Column(name = "next_step")
    private String nextStep;

    private String notes;

    protected Application() {}

    static Application createdFrom(UUID ownerId, ApplicationFields fields, Instant now) {
        Application application = new Application();
        application.id = UUID.randomUUID();
        application.ownerId = ownerId;
        application.createdAt = now;
        application.status = ApplicationStatus.SAVED;
        application.changeTo(fields, now);
        return application;
    }

    UUID getId() {
        return id;
    }

    void changeTo(ApplicationFields fields, Instant now) {
        companyName = fields.company();
        position = fields.position() != null ? fields.position() : position;
        vacancyUrl = fields.vacancyUrl() != null ? fields.vacancyUrl() : vacancyUrl;
        status = fields.status() != null ? fields.status() : status;
        appliedAt = fields.appliedAt() != null ? fields.appliedAt() : appliedAt;
        stack = fields.stack() != null ? fields.stack() : stack;
        salaryText = fields.salaryText() != null ? fields.salaryText() : salaryText;
        employmentNote = fields.employmentNote() != null ? fields.employmentNote() : employmentNote;
        nextStep = fields.nextStep() != null ? fields.nextStep() : nextStep;
        notes = fields.comment() != null ? fields.comment() : notes;
        hasLetter = fields.hasLetter() != null ? fields.hasLetter() : hasLetter;
        if (fields.sentRevisionId() != null) {
            resumeId = fields.resumeId();
            sentRevisionId = fields.sentRevisionId();
        }
        updatedAt = now;
    }
}
