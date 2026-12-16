package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManagerFactory;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Testcontainers
class ResumeListIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    ResumeService resumeService;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    EntityManagerFactory entityManagerFactory;

    private UUID alex;

    @BeforeEach
    void anOwnerWithoutCvs() {
        jdbc.update("delete from resumes");
        jdbc.update("delete from users");
        alex = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
    }

    @Test
    void listsCvsWithTheirRevisionTagsAndPinInTwoQueriesWithoutLoadingAnyHtml() {
        Instant now = Instant.parse("2026-11-02T10:00:00Z");
        store("older", "Older", now.minusSeconds(60), 3, null, "java", "angular");
        store("newer", "Newer", now, 1, now, "fullstack");
        store("bare", "Bare", now.minusSeconds(120), 2, null);
        Statistics statistics =
                entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        List<ResumeSummary> listed = resumeService.list(alex);

        assertThat(listed)
                .containsExactly(
                        new ResumeSummary("newer", "Newer", 1, now, true, List.of("fullstack")),
                        new ResumeSummary("older", "Older", 3, now.minusSeconds(60), false, List.of("angular", "java")),
                        new ResumeSummary("bare", "Bare", 2, now.minusSeconds(120), false, List.of()));
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
        assertThat(statistics.getEntityLoadCount()).isZero();
        assertThat(statistics.getEntityFetchCount()).isZero();
    }

    private void store(String slug, String title, Instant updatedAt, int revisions, Instant pinnedAt, String... tags) {
        transactionTemplate.executeWithoutResult(status -> insert(slug, title, updatedAt, revisions, pinnedAt, tags));
    }

    private void insert(String slug, String title, Instant updatedAt, int revisions, Instant pinnedAt, String... tags) {
        UUID resumeId = UUID.randomUUID();
        UUID lastRevisionId = UUID.randomUUID();
        jdbc.update(
                """
                insert into resumes (id, owner_id, slug, title, current_revision_id, pinned_at, updated_at)
                values (?, ?, ?, ?, ?, ?, ?)
                """,
                resumeId,
                alex,
                slug,
                title,
                lastRevisionId,
                pinnedAt == null ? null : Timestamp.from(pinnedAt),
                Timestamp.from(updatedAt));
        for (int number = 1; number <= revisions; number++) {
            jdbc.update("""
                    insert into resume_revisions (id, resume_id, number, author, kind, content, content_bytes,
                        template_name, template_version)
                    values (?, ?, ?, 'system', 'write', '{"big": true}', 13, 'classic', '1.0.0')
                    """, number == revisions ? lastRevisionId : UUID.randomUUID(), resumeId, number);
        }
        for (String tag : tags) {
            jdbc.update("insert into resume_tags (resume_id, tag) values (?, ?::tag)", resumeId, tag);
        }
    }
}
