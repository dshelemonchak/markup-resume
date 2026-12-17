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
}
