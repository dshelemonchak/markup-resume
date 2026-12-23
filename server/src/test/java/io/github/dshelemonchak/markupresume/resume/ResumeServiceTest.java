package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.dshelemonchak.markupresume.resume.content.Person;
import io.github.dshelemonchak.markupresume.resume.content.ResumeContent;
import io.github.dshelemonchak.markupresume.template.TemplateRef;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import io.github.dshelemonchak.markupresume.user.User;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** The same answers as listResumes and readResumeDocument in packages/app. */
@ExtendWith(MockitoExtension.class)
class ResumeServiceTest {

    private static final UUID ALEX = UUID.randomUUID();
    private static final Instant CHANGED_AT = Instant.parse("2026-11-02T10:00:00.123Z");

    @Mock
    private ResumeRepository resumeRepository;

    @Mock
    private ResumeRevisionRepository resumeRevisionRepository;

    @Mock
    private ResumeRenderer resumeRenderer;

    @InjectMocks
    private ResumeService resumeService;

    @Test
    void listsTheOwnersCvsWithTheNumberOfTheCurrentRevision() {
        UUID resumeId = UUID.randomUUID();
        given(resumeRepository.listRowsByOwnerId(ALEX))
                .willReturn(
                        List.of(new ResumeListRow(resumeId, "senior-angular", "Senior Angular", 2, CHANGED_AT, null)));
        given(resumeRepository.listTagRowsByOwnerId(ALEX))
                .willReturn(List.of(new ResumeTagRow(resumeId, Tag.JAVA), new ResumeTagRow(resumeId, Tag.ANGULAR)));

        assertThat(resumeService.list(ALEX))
                .containsExactly(new ResumeSummary(
                        "senior-angular", "Senior Angular", 2, CHANGED_AT, false, List.of("angular", "java")));
    }

    @Test
    void rendersTheCurrentRevisionForASlugAlone() {
        given(resumeRepository.findByOwnerIdAndSlugAndDeletedAtIsNull(ALEX, "senior-angular"))
                .willReturn(Optional.of(seniorAngular(2, json("Second"))));
        given(resumeRenderer.render(content("Second"), TemplateVariant.VISUAL))
                .willReturn(new RenderedResume("<html>second</html>"));

        assertThat(read("senior-angular")).isEqualTo(new ResumeDocumentResult.Found("<html>second</html>", 2, 2));
    }

    @Test
    void rendersTheRevisionAnAddressNames() {
        given(resumeRevisionRepository.findByAddress(ALEX, "senior-angular", 1))
                .willReturn(Optional.of(revisionOf(seniorAngular(2, json("Second")), 1, json("First"))));
        given(resumeRenderer.render(content("First"), TemplateVariant.VISUAL))
                .willReturn(new RenderedResume("<html>first</html>"));

        assertThat(read("senior-angular@1")).isEqualTo(new ResumeDocumentResult.Found("<html>first</html>", 1, 2));
    }

    @Test
    void readsTheStoredContentBackAsCanonicalJson() {
        String asPostgresGivesIt = """
                {"person": {"name": "Alex", "contacts": [], "headline": null}, "title": "First",
                 "sections": [], "template": "classic"}""";
        given(resumeRepository.findByOwnerIdAndSlugAndDeletedAtIsNull(ALEX, "senior-angular"))
                .willReturn(Optional.of(seniorAngular(3, asPostgresGivesIt)));

        assertThat(resumeService.readContent(ALEX, "senior-angular"))
                .isEqualTo(new ResumeContentResult.Found(json("First"), 3, 3, RevisionAuthor.USER));
        assertThat(resumeService.readContent(ALEX, "Senior Angular")).isEqualTo(new ResumeContentResult.InvalidSlug());
    }

    @Test
    void answersNotFoundForACvOrARevisionThatIsNotThere() {
        given(resumeRepository.findByOwnerIdAndSlugAndDeletedAtIsNull(ALEX, "missing"))
                .willReturn(Optional.empty());
        given(resumeRevisionRepository.findByAddress(ALEX, "senior-angular", 3)).willReturn(Optional.empty());

        assertThat(read("missing")).isEqualTo(new ResumeDocumentResult.NotFound());
        assertThat(read("senior-angular@3")).isEqualTo(new ResumeDocumentResult.NotFound());
    }

    @Test
    void looksUpNothingForAnAddressThatIsNotOne() {
        assertThat(read("Senior Angular")).isEqualTo(new ResumeDocumentResult.InvalidSlug());

        verifyNoInteractions(resumeRepository, resumeRevisionRepository);
    }

    @Test
    void rendersTheAtsVersionFromTheSameContent() {
        given(resumeRepository.findByOwnerIdAndSlugAndDeletedAtIsNull(ALEX, "senior-angular"))
                .willReturn(Optional.of(seniorAngular(1, json("Stored"))));
        given(resumeRenderer.render(content("Stored"), TemplateVariant.ATS))
                .willReturn(new RenderedResume("<html>ats</html>"));

        assertThat(resumeService.readDocument(ALEX, "senior-angular", TemplateVariant.ATS))
                .isEqualTo(new ResumeDocumentResult.Found("<html>ats</html>", 1, 1));
    }

    @Test
    void answersNoVariantWhenTheTemplateHasNoStylesForTheVersionAsked() {
        given(resumeRepository.findByOwnerIdAndSlugAndDeletedAtIsNull(ALEX, "senior-angular"))
                .willReturn(Optional.of(seniorAngular(1, json("Stored"))));
        given(resumeRenderer.render(any(), any()))
                .willThrow(new IllegalStateException("The template has no ATS version."));

        assertThat(resumeService.readDocument(ALEX, "senior-angular", TemplateVariant.ATS))
                .isEqualTo(new ResumeDocumentResult.NoVariant("The template has no ATS version."));
    }

    private ResumeDocumentResult read(String address) {
        return resumeService.readDocument(ALEX, address, TemplateVariant.VISUAL);
    }

    /** A CV whose current revision has this number and content. */
    private static Resume seniorAngular(int number, String json) {
        Resume resume = new Resume(new User(ALEX, "Alex"), "senior-angular", "Senior Angular", CHANGED_AT);
        resume.takeAsCurrent(revisionOf(resume, number, json), "Senior Angular", CHANGED_AT);
        return resume;
    }

    private static ResumeRevision revisionOf(Resume resume, int number, String json) {
        return new ResumeRevision(resume, number, null, RevisionAuthor.USER, json, new TemplateRef("classic", "1.0.0"));
    }

    private static ResumeContent content(String title) {
        return new ResumeContent(title, "classic", new Person("Alex", null, List.of()), List.of());
    }

    private static String json(String title) {
        return "{\"title\":\"" + title + "\",\"template\":\"classic\",\"person\":{\"name\":\"Alex\",\"headline\":null,"
                + "\"contacts\":[]},\"sections\":[]}";
    }
}
