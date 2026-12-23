package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContentMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Writing CVs to the database the Node app shares, as createResumeDocument and saveResumeDocument write them. */
@SpringBootTest
@Testcontainers
class ResumeWritesIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    ResumeService resumeService;

    @Autowired
    JdbcTemplate jdbc;

    private UUID alex;
    private String exampleDocument;

    @BeforeEach
    void anOwnerWithoutCvs() throws IOException {
        jdbc.update("delete from resumes");
        jdbc.update("delete from users");
        alex = jdbc.queryForObject("insert into users (name) values ('Alex') returning id", UUID.class);
        exampleDocument = Files.readString(Path.of("../packages/styles/templates/classic/example.json"));
    }

    @Test
    void createsACvWithItsFirstRevision() {
        assertThat(resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeCreateResult.Created());

        Map<String, Object> resume = jdbc.queryForMap("select * from resumes");
        Map<String, Object> revision = jdbc.queryForMap("select * from resume_revisions");
        assertThat(resume).containsEntry("slug", "senior-angular").containsEntry("title", "Example — classic template");
        assertThat(resume.get("current_revision_id")).isEqualTo(revision.get("id"));
        assertThat(revision)
                .containsEntry("number", 1)
                .containsEntry("based_on_id", null)
                .containsEntry("author", "claude")
                .containsEntry("kind", "write")
                .containsEntry("template_name", "classic")
                .containsEntry("template_version", "1.0.0");
        String canonical = jdbc.queryForObject("select content::text from resume_revisions", String.class);
        assertThat(canonical).contains("\"name\": \"Alex Morgan\"");
        String sentCanonically = ResumeContentMapper.JSON.writeValueAsString(
                ResumeContentMapper.JSON.readValue(exampleDocument, ResumeContent.class));
        assertThat(revision.get("content_bytes")).isEqualTo(sentCanonically.getBytes(StandardCharsets.UTF_8).length);
        assertThat(resumeService.readContent(alex, "senior-angular"))
                .isEqualTo(new ResumeContentResult.Found(sentCanonically, 1, 1, RevisionAuthor.CLAUDE));
    }

    @Test
    void refusesASecondCvUnderTheSameSlug() {
        resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE);

        assertThat(resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.USER))
                .isEqualTo(new ResumeCreateResult.AlreadyExists());
        assertThat(jdbc.queryForObject("select count(*) from resume_revisions", int.class))
                .isEqualTo(1);
    }

    @Test
    void writesTheNextRevisionOnTopOfTheCurrentOne() {
        resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE);

        assertThat(resumeService.saveDocument(alex, "senior-angular", changedExample(), RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeSaveResult.Saved("senior-angular", 2, 1, true));

        assertThat(numbersOfRevisions()).containsExactly(1, 2);
        assertThat(jdbc.queryForObject(
                        "select number from resume_revisions revision"
                                + " join resumes on resumes.current_revision_id = revision.id",
                        int.class))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject(
                        "select base.number from resume_revisions revision"
                                + " join resume_revisions base on base.id = revision.based_on_id"
                                + " where revision.number = 2",
                        int.class))
                .isEqualTo(1);
    }

    @Test
    void writesOnTopOfTheRevisionTheAddressNamesAndSaysWhatIsLeftOut() {
        resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE);
        resumeService.saveDocument(alex, "senior-angular", changedExample(), RevisionAuthor.CLAUDE);

        assertThat(resumeService.saveDocument(alex, "senior-angular@1", exampleDocument, RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeSaveResult.Saved("senior-angular", 3, 1, false));

        assertThat(numbersOfRevisions()).containsExactly(1, 2, 3);
    }

    @Test
    void writesNothingWhenTheContentIsTheOneTheCvAlreadyHasHoweverItIsFormatted() {
        resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE);

        assertThat(resumeService.saveDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeSaveResult.Unchanged(1));
        assertThat(resumeService.saveDocument(
                        alex, "senior-angular", exampleDocument.replace("\n", " "), RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeSaveResult.Unchanged(1));
        assertThat(numbersOfRevisions()).containsExactly(1);
    }

    @Test
    void writesNoRevisionOfACvOrARevisionThatIsNotThere() {
        resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE);

        assertThat(resumeService.saveDocument(alex, "missing", exampleDocument, RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeSaveResult.NotFound());
        assertThat(resumeService.saveDocument(alex, "senior-angular@7", exampleDocument, RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeSaveResult.UnknownRevision());
        assertThat(numbersOfRevisions()).containsExactly(1);
    }

    @Test
    void pinsAndUnpinsACvWithoutWritingARevision() {
        resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE);

        assertThat(resumeService.togglePin(alex, "senior-angular")).isEqualTo(new ResumePinResult.Pinned(true));
        assertThat(jdbc.queryForObject("select pinned_at is not null from resumes", boolean.class))
                .isTrue();
        assertThat(resumeService.togglePin(alex, "senior-angular")).isEqualTo(new ResumePinResult.Pinned(false));
        assertThat(jdbc.queryForObject("select pinned_at is null from resumes", boolean.class))
                .isTrue();
        assertThat(numbersOfRevisions()).containsExactly(1);
    }

    @Test
    void pinsNoCvThatIsNotThere() {
        assertThat(resumeService.togglePin(alex, "missing")).isEqualTo(new ResumePinResult.NotFound());
    }

    @Test
    void replacesTagsOfSeveralCvsAtOnceWithoutTouchingUpdatedAt() {
        resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE);
        resumeService.createDocument(alex, "senior-react", exampleDocument, RevisionAuthor.CLAUDE);
        resumeService.replaceTags(alex, List.of(new TagAssignment("senior-angular", List.of("fullstack"))));
        Object updatedAt =
                jdbc.queryForObject("select updated_at from resumes where slug = 'senior-angular'", Object.class);

        ResumeTagsResult result = resumeService.replaceTags(
                alex,
                List.of(
                        new TagAssignment("senior-react", List.of("react", "frontend")),
                        new TagAssignment("senior-angular", List.of("angular"))));

        assertThat(result).isInstanceOf(ResumeTagsResult.Replaced.class);
        assertThat(tagsOf("senior-angular")).containsExactly("angular");
        assertThat(tagsOf("senior-react")).containsExactlyInAnyOrder("react", "frontend");
        assertThat(jdbc.queryForObject("select updated_at from resumes where slug = 'senior-angular'", Object.class))
                .isEqualTo(updatedAt);
        assertThat(resumeService.replaceTags(alex, List.of(new TagAssignment("senior-react", List.of()))))
                .isInstanceOf(ResumeTagsResult.Replaced.class);
        assertThat(tagsOf("senior-react")).isEmpty();
    }

    @Test
    void replacesNoTagsWhenAnyAssignmentIsRefused() {
        resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE);
        TagAssignment valid = new TagAssignment("senior-angular", List.of("react"));

        assertThat(resumeService.replaceTags(alex, List.of())).isEqualTo(new ResumeTagsResult.Empty());
        assertThat(resumeService.replaceTags(alex, List.of(valid, valid)))
                .isEqualTo(new ResumeTagsResult.DuplicateSlug("senior-angular"));
        assertThat(resumeService.replaceTags(alex, List.of(valid, new TagAssignment("Bad_Slug", List.of()))))
                .isEqualTo(new ResumeTagsResult.InvalidSlug("Bad_Slug"));
        assertThat(resumeService.replaceTags(alex, List.of(valid, new TagAssignment("missing", List.of()))))
                .isEqualTo(new ResumeTagsResult.NotFound("missing"));
        assertThat(resumeService.replaceTags(
                        alex, List.of(valid, new TagAssignment("senior-angular-2", List.of("vue")))))
                .isEqualTo(new ResumeTagsResult.UnknownTag("vue"));

        assertThat(tagsOf("senior-angular")).isEmpty();
    }

    @Test
    void refusesADocumentOf300KiBAndDoesNotRefuseOneOf200KiBForItsSize() {
        String over = exampleDocument + " ".repeat(300 * 1024);
        String under = exampleDocument + " ".repeat(200 * 1024);

        assertThat(resumeService.createDocument(alex, "senior-angular", over, RevisionAuthor.CLAUDE))
                .isInstanceOf(ResumeRejection.TooLarge.class);
        assertThat(resumeService.createDocument(alex, "senior-angular", under, RevisionAuthor.CLAUDE))
                .isNotInstanceOf(ResumeRejection.TooLarge.class);
    }

    @Test
    void storesNothingThatTheBoundaryOrTheSlugRulesRefuse() {
        String tooLarge = exampleDocument + " ".repeat(ResumeService.MAX_DOCUMENT_BYTES);

        assertThat(resumeService.createDocument(alex, "Senior_Angular", exampleDocument, RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeRejection.InvalidSlug());
        assertThat(resumeService.createDocument(alex, "senior-angular", tooLarge, RevisionAuthor.CLAUDE))
                .isInstanceOf(ResumeRejection.TooLarge.class);
        assertThat(resumeService.createDocument(alex, "senior-angular", "<p>not a CV</p>", RevisionAuthor.CLAUDE))
                .isInstanceOf(ResumeRejection.InvalidDocument.class);
        assertThat(resumeService.createDocument(
                        alex,
                        "senior-angular",
                        exampleDocument.replace("\"experience\"", "\"projects\""),
                        RevisionAuthor.CLAUDE))
                .isInstanceOf(ResumeRejection.InvalidDocument.class);
        assertThat(resumeService.saveDocument(alex, "senior-angular@0", exampleDocument, RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeRejection.InvalidSlug());

        assertThat(jdbc.queryForObject("select count(*) from resumes", int.class))
                .isZero();
    }

    private List<String> tagsOf(String slug) {
        return jdbc.queryForList(
                "select tag::text from resume_tags join resumes on resumes.id = resume_id where slug = ?",
                String.class,
                slug);
    }

    @Test
    void savesTheUsersEditAsTheirOwnRevision() {
        resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE);

        assertThat(resumeService.saveEdit(alex, "senior-angular", 1, 1, changedExample()))
                .isEqualTo(new ResumeSaveResult.Saved("senior-angular", 2, 1, true));

        assertThat(jdbc.queryForObject("select author::text from resume_revisions where number = 2", String.class))
                .isEqualTo("user");
    }

    @Test
    void writesNothingOverARevisionTheUserHasNotSeenUntilTheyKeepEditing() {
        resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE);
        resumeService.saveDocument(alex, "senior-angular", changedExample(), RevisionAuthor.CLAUDE);
        String mine = exampleDocument.replace("Alex Morgan", "Sam Morgan");

        assertThat(resumeService.saveEdit(alex, "senior-angular", 1, 1, mine))
                .isEqualTo(new ResumeEditResult.Conflict(2, RevisionAuthor.CLAUDE));
        assertThat(numbersOfRevisions()).containsExactly(1, 2);

        assertThat(resumeService.saveEdit(alex, "senior-angular", 1, 2, mine))
                .isEqualTo(new ResumeSaveResult.Saved("senior-angular", 3, 1, false));
        assertThat(jdbc.queryForObject(
                        "select base.number from resume_revisions revision"
                                + " join resume_revisions base on base.id = revision.based_on_id"
                                + " where revision.number = 3",
                        int.class))
                .isEqualTo(1);
    }

    @Test
    void reportsContentTheCvAlreadyHasBeforeAnyConflict() {
        resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE);
        resumeService.saveDocument(alex, "senior-angular", changedExample(), RevisionAuthor.CLAUDE);

        assertThat(resumeService.saveEdit(alex, "senior-angular", 1, 1, changedExample()))
                .isEqualTo(new ResumeSaveResult.Unchanged(2));
        assertThat(numbersOfRevisions()).containsExactly(1, 2);
    }

    @Test
    void savesNothingOnABaseThatIsNotThere() {
        resumeService.createDocument(alex, "senior-angular", exampleDocument, RevisionAuthor.CLAUDE);

        for (int basedOn : new int[] {-1, 0, 2}) {
            assertThat(resumeService.saveEdit(alex, "senior-angular", basedOn, 1, changedExample()))
                    .isEqualTo(new ResumeSaveResult.UnknownRevision());
        }
        assertThat(numbersOfRevisions()).containsExactly(1);
    }

    /** The same content with one word changed: still a CV the boundary accepts, but not the stored one. */
    private String changedExample() {
        return exampleDocument.replace("Alex Morgan", "Alexandra Morgan");
    }

    private List<Integer> numbersOfRevisions() {
        return jdbc.queryForList("select number from resume_revisions order by number", Integer.class);
    }
}
