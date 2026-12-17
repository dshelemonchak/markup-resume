package io.github.dshelemonchak.markupresume.resume.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.dshelemonchak.markupresume.resume.ResumeDocumentValidator;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContentMapper;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class HtmlRevisionsToJsonMigrationIT {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final String TEMPLATES = "../packages/styles/templates";

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;
    private UUID owner;

    @BeforeEach
    void aDatabaseAtV5() {
        dataSource = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("drop schema public cascade; create schema public");
        flyway().target("5").load().migrate();
        owner = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
    }

    @Test
    void keepsOnlyTheCurrentRevisionOfEveryCvAsValidatedJson() throws IOException {
        String classic = fixture("classic-example.html");
        String devClassic = fixture("dev-classic-example.html");
        List<UUID> angular = storeCv("senior-angular", null, classic, classic, classic.replace("Alex Morgan", "Alexa"));
        List<UUID> trashed = storeCv("old-dev", Instant.parse("2026-12-01T00:00:00Z"), devClassic, devClassic);
        UUID sentOld = storeVacancy(angular.getFirst(), angular.get(1));
        UUID sentCurrent = storeVacancy(trashed.getFirst(), trashed.get(1));

        migrateToV6();

        assertThat(jdbc.queryForList("select id, number, based_on_id, template_name, template_version, content_bytes"
                        + " from resume_revisions order by template_name"))
                .containsExactly(survivor(angular.get(2), "classic"), survivor(trashed.get(1), "dev-classic"));
        assertThat(contentOf(angular.get(2)).person().name()).isEqualTo("Alexa");
        assertThat(contentOf(trashed.get(1)).template()).isEqualTo("dev-classic");
        assertThat(sentRevisionOf(sentOld)).isNull();
        assertThat(sentRevisionOf(sentCurrent)).isEqualTo(trashed.get(1));
        assertThat(columnsOfRevisions()).contains("content", "content_bytes").doesNotContain("html");
        assertThat(jdbc.queryForObject(
                        "select bool_and(is_nullable = 'NO') from information_schema.columns"
                                + " where table_name = 'resume_revisions' and column_name in ('content', 'content_bytes')",
                        Boolean.class))
                .isTrue();
    }

    @Test
    void abortsAndRollsBackWhenACurrentRevisionDoesNotMap() throws IOException {
        storeCv("senior-angular", null, fixture("classic-example.html"));
        storeCv("broken", null, "<!doctype html><html><head><title>x</title></head><body>no CV</body></html>");

        assertThatThrownBy(this::migrateToV6).hasStackTraceContaining("CV broken");

        assertThat(columnsOfRevisions()).contains("html").doesNotContain("content");
        assertThat(jdbc.queryForObject("select count(*) from resume_revisions", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void abortsAndRollsBackWhenACurrentRevisionMapsToContentItsTemplateRefuses() throws IOException {
        String projectsInClassic = fixture("classic-example.html")
                .replace("resume-experience-header", "resume-projects-header")
                .replace("class=\"resume-experience\"", "class=\"resume-projects\"");
        storeCv("senior-angular", null, projectsInClassic);

        assertThatThrownBy(this::migrateToV6).hasStackTraceContaining("has no \"projects\" section");

        assertThat(columnsOfRevisions()).contains("html").doesNotContain("content");
    }

    private Map<String, Object> survivor(UUID id, String template) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", id);
        row.put("number", 1);
        row.put("based_on_id", null);
        row.put("template_name", template);
        row.put("template_version", "1.0.0");
        row.put("content_bytes", canonicalBytes(id));
        return row;
    }

    private void migrateToV6() {
        ResumeDocumentValidator validator =
                new ResumeDocumentValidator(new TemplateLibrary(TEMPLATES, "../packages/styles/ats"));
        flyway().javaMigrations(new HtmlRevisionsToJsonMigration(validator))
                .load()
                .migrate();
    }

    private FluentConfiguration flyway() {
        return Flyway.configure().dataSource(dataSource).locations("classpath:db/migration");
    }

    /** A CV whose revisions each build on the one before, the last one current; the ids in order. */
    private List<UUID> storeCv(String slug, Instant deletedAt, String... htmls) {
        UUID resumeId = UUID.randomUUID();
        List<UUID> revisionIds =
                Stream.generate(UUID::randomUUID).limit(htmls.length).toList();
        new TransactionTemplate(new DataSourceTransactionManager(dataSource)).executeWithoutResult(status -> {
            jdbc.update(
                    "insert into resumes (id, owner_id, slug, title, current_revision_id, deleted_at)"
                            + " values (?, ?, ?, ?, ?, ?)",
                    resumeId,
                    owner,
                    slug,
                    slug,
                    revisionIds.getLast(),
                    deletedAt == null ? null : Timestamp.from(deletedAt));
            for (int index = 0; index < htmls.length; index++) {
                jdbc.update(
                        """
                        insert into resume_revisions
                            (id, resume_id, number, based_on_id, author, kind, html, template_name, template_version)
                        values (?, ?, ?, ?, 'claude', 'write', ?, 'classic', '0.0.4')
                        """,
                        revisionIds.get(index),
                        resumeId,
                        index + 1,
                        index == 0 ? null : revisionIds.get(index - 1),
                        htmls[index]);
            }
        });
        return revisionIds;
    }

    private UUID storeVacancy(UUID anyRevisionOfTheCv, UUID sentRevision) {
        return jdbc.queryForObject("""
                insert into vacancies (owner_id, resume_id, sent_revision_id)
                select ?, resume_id, ? from resume_revisions where id = ?
                returning id
                """, UUID.class, owner, sentRevision, anyRevisionOfTheCv);
    }

    private UUID sentRevisionOf(UUID vacancy) {
        return jdbc.queryForObject("select sent_revision_id from applications where id = ?", UUID.class, vacancy);
    }

    private ResumeContent contentOf(UUID revision) {
        return ResumeContentMapper.JSON.readValue(
                jdbc.queryForObject("select content::text from resume_revisions where id = ?", String.class, revision),
                ResumeContent.class);
    }

    private int canonicalBytes(UUID revision) {
        return ResumeContentMapper.JSON.writeValueAsString(contentOf(revision)).getBytes(StandardCharsets.UTF_8).length;
    }

    private List<String> columnsOfRevisions() {
        return jdbc.queryForList(
                "select column_name from information_schema.columns where table_name = 'resume_revisions'",
                String.class);
    }

    private static String fixture(String name) throws IOException {
        try (InputStream in = HtmlRevisionsToJsonMigrationIT.class.getResourceAsStream("/migration/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
