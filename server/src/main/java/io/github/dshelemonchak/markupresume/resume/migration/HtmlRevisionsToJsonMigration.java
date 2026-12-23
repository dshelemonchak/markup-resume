package io.github.dshelemonchak.markupresume.resume.migration;

import io.github.dshelemonchak.markupresume.resume.ResumeDocumentValidation;
import io.github.dshelemonchak.markupresume.resume.ResumeDocumentValidator;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContentMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.migration.Context;
import org.flywaydb.core.api.migration.JavaMigration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Component;

/**
 * V6 (ADR-0031). A Spring bean outside db.migration because the validator needs the template library; it must not
 * inject JdbcTemplate or EntityManager, which wait for Flyway, and runs all SQL on Flyway's own transaction.
 */
@Component
public class HtmlRevisionsToJsonMigration implements JavaMigration {

    private final ResumeDocumentValidator validator;

    public HtmlRevisionsToJsonMigration(ResumeDocumentValidator validator) {
        this.validator = validator;
    }

    @Override
    public MigrationVersion getVersion() {
        return MigrationVersion.fromVersion("6");
    }

    @Override
    public String getDescription() {
        return "html revisions to json content";
    }

    @Override
    public Integer getChecksum() {
        return null;
    }

    @Override
    public boolean canExecuteInTransaction() {
        return true;
    }

    @Override
    public void migrate(Context context) {
        JdbcTemplate jdbc = new JdbcTemplate(new SingleConnectionDataSource(context.getConnection(), true));
        jdbc.execute("alter table resume_revisions add column content jsonb, add column content_bytes integer");
        List<CurrentRevision> currentRevisions = jdbc.query(
                "select id, slug, current_revision_id from resumes order by id",
                (row, index) -> new CurrentRevision(
                        row.getObject("id", UUID.class),
                        row.getString("slug"),
                        row.getObject("current_revision_id", UUID.class)));
        for (CurrentRevision current : currentRevisions) {
            convert(jdbc, current);
        }
        jdbc.update("""
                update vacancies set sent_revision_id = null
                where sent_revision_id is not null
                  and sent_revision_id not in (select current_revision_id from resumes)
                """);
        jdbc.update(
                "update resume_revisions set based_on_id = null where id in (select current_revision_id from resumes)");
        jdbc.update("delete from resume_revisions where id not in (select current_revision_id from resumes)");
        jdbc.update("update resume_revisions set number = 1");
        // The deferred resumes_current_revision_fk leaves trigger events pending, and ALTER TABLE refuses those.
        jdbc.execute("set constraints all immediate");
        jdbc.execute("""
                alter table resume_revisions
                    alter column content set not null,
                    alter column content_bytes set not null,
                    drop constraint resume_revisions_html_check,
                    drop column html
                """);
    }

    private void convert(JdbcTemplate jdbc, CurrentRevision current) {
        String html = jdbc.queryForObject(
                "select html from resume_revisions where id = ?", String.class, current.revisionId());
        String mapped;
        try {
            mapped = ResumeContentMapper.JSON.writeValueAsString(HtmlToJsonMigration.map(html));
        } catch (HtmlToJsonMigrationException unmappable) {
            throw new IllegalStateException(
                    "CV " + current.slug() + " (" + current.resumeId() + ") does not map to JSON: "
                            + unmappable.getMessage(),
                    unmappable);
        }
        switch (validator.validate(mapped)) {
            case ResumeDocumentValidation.Invalid invalid ->
                throw new IllegalStateException("CV " + current.slug() + " (" + current.resumeId()
                        + ") maps to invalid JSON content: "
                        + invalid.problems().stream()
                                .map(problem -> problem.message())
                                .collect(Collectors.joining(" ")));
            case ResumeDocumentValidation.Valid valid ->
                jdbc.update(
                        """
                        update resume_revisions
                        set content = ?::jsonb, content_bytes = ?, template_name = ?, template_version = ?
                        where id = ?
                        """,
                        valid.json(),
                        valid.json().getBytes(StandardCharsets.UTF_8).length,
                        valid.template().name(),
                        valid.template().version(),
                        current.revisionId());
        }
    }

    private record CurrentRevision(UUID resumeId, String slug, UUID revisionId) {}
}
