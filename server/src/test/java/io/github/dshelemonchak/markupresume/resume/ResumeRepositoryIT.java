package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.resume.migration.HtmlRevisionsToJsonMigration;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The CVs the Node app writes, read back from Postgres on the schema of V1. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import({HtmlRevisionsToJsonMigration.class, ResumeDocumentValidator.class, TemplateLibrary.class})
class ResumeRepositoryIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:18-alpine").withInitScript("db/migration/V1__node_schema.sql");

    private static final Instant CHANGED_AT = Instant.parse("2026-11-02T10:00:00Z");

    @Autowired
    ResumeRepository resumeRepository;

    @Autowired
    ResumeRevisionRepository resumeRevisionRepository;

    /** The CVs are written as the Node app writes them, in SQL: this server only reads them. */
    @Autowired
    DataSource dataSource;

    private JdbcTemplate jdbc;
    private UUID alex;
    private UUID someoneElse;

    @BeforeEach
    void signInTwoUsers() {
        jdbc = new JdbcTemplate(dataSource);
        alex = createUser("Alex");
        someoneElse = createUser("Sam");
    }

    @Test
    void listsTheOwnersCvsMostRecentlyChangedFirst() {
        store(alex, "older", "Older", CHANGED_AT.minus(Duration.ofDays(1)));
        store(alex, "newer", "Newer", CHANGED_AT);

        List<ResumeListRow> listed = resumeRepository.listRowsByOwnerId(alex);

        assertThat(listed).extracting(ResumeListRow::slug).containsExactly("newer", "older");
        assertThat(listed).extracting(ResumeListRow::title).containsExactly("Newer", "Older");
    }

    @Test
    void listsTheCurrentRevisionAndWhetherTheCvIsPinned() {
        UUID resumeId = store(alex, "senior-angular", "Senior Angular", CHANGED_AT);
        addRevision(resumeId, 2, "<html>second</html>");
        jdbc.update("update resumes set pinned_at = ? where id = ?", Timestamp.from(CHANGED_AT), resumeId);

        assertThat(resumeRepository.listRowsByOwnerId(alex)).singleElement().satisfies(listedResume -> {
            assertThat(listedResume.revision()).isEqualTo(2);
            assertThat(listedResume.pinnedAt()).isEqualTo(CHANGED_AT);
        });
    }

    @Test
    void readsTheTagsOfAListedCvAsTheyAreSpelledInPostgres() {
        UUID resumeId = store(alex, "senior-angular", "Senior Angular", CHANGED_AT);
        jdbc.update(
                "insert into resume_tags (resume_id, tag) values (?, 'angular'::tag), (?, 'fullstack'::tag), (?, 'java'::tag)",
                resumeId,
                resumeId,
                resumeId);

        assertThat(resumeRepository.listTagRowsByOwnerId(alex))
                .extracting(ResumeTagRow::tag)
                .containsExactlyInAnyOrder(Tag.ANGULAR, Tag.FULLSTACK, Tag.JAVA);
    }

    @Test
    void writesTagsInLowerCaseAndReplacesTheSet() {
        UUID resumeId = store(alex, "senior-angular", "Senior Angular", CHANGED_AT);
        Resume resume = resumeRepository
                .findAndLockByOwnerIdAndSlug(alex, "senior-angular")
                .orElseThrow();
        resume.replaceTags(java.util.Set.of(Tag.REACT, Tag.FRONTEND));
        resumeRepository.flush();
        assertThat(jdbc.queryForList("select tag::text from resume_tags where resume_id = ?", String.class, resumeId))
                .containsExactlyInAnyOrder("react", "frontend");

        resume.replaceTags(java.util.Set.of(Tag.REACT));
        resumeRepository.flush();
        assertThat(jdbc.queryForList("select tag::text from resume_tags where resume_id = ?", String.class, resumeId))
                .containsExactly("react");
    }

    @Test
    void leavesOutCvsInTheTrashAndThoseOfAnotherOwner() {
        UUID trashed = store(alex, "trashed", "Trashed", CHANGED_AT);
        jdbc.update("update resumes set deleted_at = ? where id = ?", Timestamp.from(CHANGED_AT), trashed);
        store(someoneElse, "theirs", "Theirs", CHANGED_AT);

        assertThat(resumeRepository.listRowsByOwnerId(alex)).isEmpty();
        assertThat(resumeRepository.listTagRowsByOwnerId(alex)).isEmpty();
        assertThat(resumeRepository.findByOwnerIdAndSlugAndDeletedAtIsNull(alex, "trashed"))
                .isEmpty();
        assertThat(resumeRepository.findByOwnerIdAndSlugAndDeletedAtIsNull(alex, "theirs"))
                .isEmpty();
    }

    @Test
    void findsACvBySlugWithItsCurrentRevision() {
        addRevision(store(alex, "senior-angular", "Senior Angular", CHANGED_AT), 2, "<html>second</html>");

        assertThat(resumeRepository.findByOwnerIdAndSlugAndDeletedAtIsNull(alex, "senior-angular"))
                .map(Resume::getCurrentRevision)
                .map(ResumeRevision::getContent)
                .contains("\"<html>second</html>\"");
    }

    @Test
    void findsARevisionByItsNumberNextToTheCurrentOne() {
        addRevision(store(alex, "senior-angular", "Senior Angular", CHANGED_AT), 2, "<html>second</html>");

        assertThat(resumeRevisionRepository.findByAddress(alex, "senior-angular", 1))
                .map(ResumeRevision::getContent)
                .contains("\"<html>first</html>\"");
        assertThat(resumeRevisionRepository.findByAddress(alex, "senior-angular", 1))
                .map(found -> found.getResume().getCurrentRevision().getNumber())
                .contains(2);
    }

    @Test
    void findsNoRevisionOfAnotherOwnerAndNoneThatIsNotThere() {
        store(alex, "senior-angular", "Senior Angular", CHANGED_AT);

        assertThat(resumeRevisionRepository.findByAddress(someoneElse, "senior-angular", 1))
                .isEmpty();
        assertThat(resumeRevisionRepository.findByAddress(alex, "senior-angular", 2))
                .isEmpty();
    }

    private UUID createUser(String name) {
        return jdbc.queryForObject("insert into users (name) values (?) returning id", UUID.class, name);
    }

    /**
     * A CV with its first revision. The CV points at a revision that is written after it, which the foreign key
     * allows because it is checked at commit (ADR-0025).
     */
    private UUID store(UUID ownerId, String slug, String title, Instant updatedAt) {
        UUID resumeId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        jdbc.update("""
                insert into resumes (id, owner_id, slug, title, current_revision_id, updated_at)
                values (?, ?, ?, ?, ?, ?)
                """, resumeId, ownerId, slug, title, revisionId, Timestamp.from(updatedAt));
        insertRevision(revisionId, resumeId, 1, "<html>first</html>");
        return resumeId;
    }

    /** The next revision of a CV, which becomes the current one. */
    private UUID addRevision(UUID resumeId, int number, String html) {
        UUID revisionId = UUID.randomUUID();
        insertRevision(revisionId, resumeId, number, html);
        jdbc.update("update resumes set current_revision_id = ? where id = ?", revisionId, resumeId);
        return resumeId;
    }

    private void insertRevision(UUID revisionId, UUID resumeId, int number, String text) {
        jdbc.update("""
                insert into resume_revisions (id, resume_id, number, author, kind, content, content_bytes,
                    template_name, template_version)
                values (?, ?, ?, 'system', 'write', to_jsonb(?::text), 1, 'classic', '1.0.0')
                """, revisionId, resumeId, number, text);
    }
}
