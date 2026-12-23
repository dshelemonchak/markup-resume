package io.github.dshelemonchak.markupresume.resume.migration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.resume.ResumeDocumentValidator;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContentMapper;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class DevClassicToClassicMigrationIT {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final String UNCHANGED =
            "select id, number, based_on_id, author, kind, template_version, created_at from resume_revisions"
                    + " order by id";

    private static final String WHOLE_CLASSIC_ROW =
            "select content::text, template_name, content_bytes from resume_revisions where id = ?";

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;
    private UUID owner;

    @Test
    void movesEveryDevClassicRevisionToClassic() {
        dataSource = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        migrateTo("8");
        owner = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
        String projects = "{\"type\":\"projects\",\"title\":\"Open Source\",\"items\":[]}";
        List<UUID> current =
                storeCv("current", null, content("dev-classic", "Zoë", ""), content("dev-classic", "Alex", projects));
        List<UUID> trashed =
                storeCv("trashed", Instant.parse("2026-12-01T00:00:00Z"), content("dev-classic", "Alex", ""));
        List<UUID> classic = storeCv("classic", null, content("classic", "Alex", ""));
        List<Map<String, Object>> before = jdbc.queryForList(UNCHANGED);
        Map<String, Object> classicBefore = jdbc.queryForMap(WHOLE_CLASSIC_ROW, classic.getFirst());
        List<Map<String, Object>> resumesBefore = jdbc.queryForList("select * from resumes order by id");

        migrateTo("9");

        for (UUID revision : List.of(current.get(0), current.get(1), trashed.getFirst())) {
            Map<String, Object> row = jdbc.queryForMap(WHOLE_CLASSIC_ROW, revision);
            ResumeContent content =
                    ResumeContentMapper.JSON.readValue((String) row.get("content"), ResumeContent.class);
            assertThat(content.template()).isEqualTo("classic");
            assertThat(row.get("template_name")).isEqualTo("classic");
            assertThat(row.get("content_bytes"))
                    .isEqualTo(ResumeContentMapper.JSON
                            .writeValueAsString(content)
                            .getBytes(StandardCharsets.UTF_8)
                            .length);
        }
        assertThat(jdbc.queryForObject(
                        "select content -> 'sections' -> 0 ->> 'type' from resume_revisions where id = ?",
                        String.class,
                        current.get(1)))
                .isEqualTo("projects");
        assertThat(jdbc.queryForMap(WHOLE_CLASSIC_ROW, classic.getFirst())).isEqualTo(classicBefore);
        assertThat(jdbc.queryForList(UNCHANGED)).isEqualTo(before);
        assertThat(jdbc.queryForList("select * from resumes order by id")).isEqualTo(resumesBefore);
        assertThat(jdbc.queryForObject(
                        "select count(*) from resume_revisions"
                                + " where template_name = 'dev-classic' or content ->> 'template' = 'dev-classic'",
                        Integer.class))
                .isZero();
    }

    private void migrateTo(String version) {
        ResumeDocumentValidator validator = new ResumeDocumentValidator(
                new TemplateLibrary("../packages/styles/templates", "../packages/styles/ats"));
        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .javaMigrations(new HtmlRevisionsToJsonMigration(validator))
                .target(version)
                .load()
                .migrate();
    }

    private static String content(String template, String name, String sections) {
        String json = "{\"title\":\"CV\",\"template\":\"" + template + "\",\"person\":{\"name\":\"" + name
                + "\",\"headline\":null,\"contacts\":[]},\"sections\":[" + sections + "]}";
        return ResumeContentMapper.JSON.writeValueAsString(
                ResumeContentMapper.JSON.readValue(json, ResumeContent.class));
    }

    private List<UUID> storeCv(String slug, Instant deletedAt, String... contents) {
        UUID resumeId = UUID.randomUUID();
        List<UUID> revisionIds =
                Stream.generate(UUID::randomUUID).limit(contents.length).toList();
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
            for (int index = 0; index < contents.length; index++) {
                jdbc.update(
                        """
                        insert into resume_revisions (id, resume_id, number, based_on_id, author, kind,
                            content, content_bytes, template_name, template_version)
                        values (?, ?, ?, ?, 'claude', 'write', ?::jsonb, ?, ?, '1.0.0')
                        """,
                        revisionIds.get(index),
                        resumeId,
                        index + 1,
                        index == 0 ? null : revisionIds.get(index - 1),
                        contents[index],
                        contents[index].getBytes(StandardCharsets.UTF_8).length,
                        ResumeContentMapper.JSON
                                .readValue(contents[index], ResumeContent.class)
                                .template());
            }
        });
        return revisionIds;
    }
}
