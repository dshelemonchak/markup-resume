package io.github.dshelemonchak.markupresume.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class ApplicationListIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    ApplicationService applicationService;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transactionTemplate;

    private UUID alex;
    private UUID sam;

    @BeforeEach
    void twoOwnersWithoutApplications() {
        jdbc.update("delete from applications");
        jdbc.update("delete from resumes");
        jdbc.update("delete from users");
        alex = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
        sam = jdbc.queryForObject("insert into users (name) values ('Sam') returning id", UUID.class);
    }

    @Test
    void listsOnlyTheOwnersApplicationsWithoutTheDeletedOnes() {
        insert(alex, "Mine", "applied", "2026-11-02T10:00:00Z", "2026-11-01T10:00:00Z", false);
        insert(alex, "Gone", "applied", "2026-11-03T10:00:00Z", "2026-11-01T10:00:00Z", true);
        insert(sam, "Theirs", "applied", "2026-11-04T10:00:00Z", "2026-11-01T10:00:00Z", false);

        assertThat(applicationService.list(alex))
                .extracting(ApplicationRow::company)
                .containsExactly("Mine");
    }

    @Test
    void ordersByAppliedAtNewestFirstWithUnappliedLastByCreation() {
        insert(alex, "Old", "applied", "2026-11-01T10:00:00Z", "2026-10-01T10:00:00Z", false);
        insert(alex, "New", "interview", "2026-11-05T10:00:00Z", "2026-10-01T10:00:00Z", false);
        insert(alex, "SavedEarly", "saved", null, "2026-10-02T10:00:00Z", false);
        insert(alex, "SavedLate", "saved", null, "2026-10-03T10:00:00Z", false);

        assertThat(applicationService.list(alex))
                .extracting(ApplicationRow::company)
                .containsExactly("New", "Old", "SavedLate", "SavedEarly");
    }

    @Test
    void mapsNoReplyAndShowsTheSentRevisionOnlyWhenThereIsOne() {
        UUID resumeId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        transactionTemplate.executeWithoutResult(status -> {
            jdbc.update("""
                insert into resumes (id, owner_id, slug, title, current_revision_id, updated_at)
                values (?, ?, 'senior-angular', 'Senior', ?, now())
                """, resumeId, alex, revisionId);
            for (int number = 1; number <= 2; number++) {
                jdbc.update("""
                    insert into resume_revisions (id, resume_id, number, author, kind, content, content_bytes,
                        template_name, template_version)
                    values (?, ?, ?, 'system', 'write', '{}', 2, 'classic', '1.0.0')
                    """, number == 2 ? revisionId : UUID.randomUUID(), resumeId, number);
            }
        });
        insert(alex, "Sent", "no_reply", "2026-11-05T10:00:00Z", "2026-10-01T10:00:00Z", false);
        insert(alex, "Bare", "applied", "2026-11-01T10:00:00Z", "2026-10-01T10:00:00Z", false);
        jdbc.update(
                "update applications set resume_id = ?, sent_revision_id = ? where company_name = 'Sent'",
                resumeId,
                revisionId);
        jdbc.update("update applications set resume_id = ? where company_name = 'Bare'", resumeId);

        List<ApplicationRow> listed = applicationService.list(alex);

        assertThat(listed)
                .extracting(ApplicationRow::status)
                .containsExactly(ApplicationStatus.NO_REPLY, ApplicationStatus.APPLIED);
        assertThat(ApplicationController.ApplicationResponse.of(listed.get(0)).sentRevision())
                .isEqualTo("senior-angular@2");
        assertThat(ApplicationController.ApplicationResponse.of(listed.get(1)).sentRevision())
                .isNull();
    }

    @Test
    void flagsApplicationsOfSoftDeletedResumesAndKeepsTheirSentRevision() {
        UUID resumeId = storeResumeWithRevision("old-cv");
        UUID revisionId =
                jdbc.queryForObject("select current_revision_id from resumes where id = ?", UUID.class, resumeId);
        insert(alex, "Kept", "applied", "2026-11-05T10:00:00Z", "2026-10-01T10:00:00Z", false);
        insert(alex, "Bare", "applied", "2026-11-01T10:00:00Z", "2026-10-01T10:00:00Z", false);
        jdbc.update(
                "update applications set resume_id = ?, sent_revision_id = ? where company_name = 'Kept'",
                resumeId,
                revisionId);
        jdbc.update("update resumes set deleted_at = now() where id = ?", resumeId);

        List<ApplicationController.ApplicationResponse> listed = applicationService.list(alex).stream()
                .map(ApplicationController.ApplicationResponse::of)
                .toList();

        assertThat(listed.get(0).sentRevision()).isEqualTo("old-cv@1");
        assertThat(listed.get(0).resumeDeleted()).isTrue();
        assertThat(listed.get(1).sentRevision()).isNull();
        assertThat(listed.get(1).resumeDeleted()).isFalse();
    }

    @Test
    void hardDeletingAResumeKeepsItsApplicationsWithoutResumeAndRevision() {
        UUID resumeId = storeResumeWithRevision("gone-cv");
        UUID revisionId =
                jdbc.queryForObject("select current_revision_id from resumes where id = ?", UUID.class, resumeId);
        insert(alex, "Survivor", "applied", "2026-11-05T10:00:00Z", "2026-10-01T10:00:00Z", false);
        jdbc.update("update applications set resume_id = ?, sent_revision_id = ?", resumeId, revisionId);

        jdbc.update("delete from resumes where id = ?", resumeId);

        assertThat(jdbc.queryForList(
                        "select resume_id, sent_revision_id from applications where company_name = 'Survivor'"))
                .singleElement()
                .satisfies(row -> {
                    assertThat(row.get("resume_id")).isNull();
                    assertThat(row.get("sent_revision_id")).isNull();
                });
    }

    private UUID storeResumeWithRevision(String slug) {
        UUID resumeId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        transactionTemplate.executeWithoutResult(status -> {
            jdbc.update("""
                insert into resumes (id, owner_id, slug, title, current_revision_id, updated_at)
                values (?, ?, ?, 'Title', ?, now())
                """, resumeId, alex, slug, revisionId);
            jdbc.update("""
                insert into resume_revisions (id, resume_id, number, author, kind, content, content_bytes,
                    template_name, template_version)
                values (?, ?, 1, 'system', 'write', '{}', 2, 'classic', '1.0.0')
                """, revisionId, resumeId);
        });
        return resumeId;
    }

    @Test
    void mapsEveryColumnToItsOwnField() {
        UUID resumeId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        transactionTemplate.executeWithoutResult(status -> {
            jdbc.update("""
                insert into resumes (id, owner_id, slug, title, current_revision_id, updated_at)
                values (?, ?, 'full-stack', 'Full', ?, now())
                """, resumeId, alex, revisionId);
            jdbc.update("""
                insert into resume_revisions (id, resume_id, number, author, kind, content, content_bytes,
                    template_name, template_version)
                values (?, ?, 3, 'system', 'write', '{}', 2, 'classic', '1.0.0')
                """, revisionId, resumeId);
        });
        UUID id = jdbc.queryForObject("""
                insert into applications (owner_id, resume_id, sent_revision_id, url, company_name, "position", notes,
                    status, applied_at, updated_at, stack, salary_text, employment_note, next_step, has_letter)
                values (?, ?, ?, 'https://jobs.example/1', 'Acme', 'Lead dev', 'a note', 'interview'::application_status,
                    '2026-11-02T10:00:00.123Z', '2026-11-03T11:00:00.456Z', 'Java, Angular', '5000 EUR',
                    'remote contract', 'call on Monday', true)
                returning id
                """, UUID.class, alex, resumeId, revisionId);

        ApplicationController.ApplicationResponse response = ApplicationController.ApplicationResponse.of(
                applicationService.list(alex).getFirst());

        assertThat(response)
                .isEqualTo(new ApplicationController.ApplicationResponse(
                        id.toString(),
                        "Acme",
                        "Lead dev",
                        "https://jobs.example/1",
                        ApplicationStatus.INTERVIEW,
                        "full-stack@3",
                        false,
                        true,
                        "2026-11-02T10:00:00.123Z",
                        "2026-11-03T11:00:00.456Z",
                        "Java, Angular",
                        "5000 EUR",
                        "remote contract",
                        "call on Monday",
                        "a note"));
    }

    private void insert(
            UUID owner, String company, String status, String appliedAt, String createdAt, boolean deleted) {
        jdbc.update(
                """
                insert into applications (owner_id, company_name, status, applied_at, created_at, deleted_at)
                values (?, ?, ?::application_status, ?, ?, ?)
                """,
                owner,
                company,
                status,
                appliedAt == null ? null : Timestamp.from(Instant.parse(appliedAt)),
                Timestamp.from(Instant.parse(createdAt)),
                deleted ? Timestamp.from(Instant.parse("2026-11-06T10:00:00Z")) : null);
    }
}
