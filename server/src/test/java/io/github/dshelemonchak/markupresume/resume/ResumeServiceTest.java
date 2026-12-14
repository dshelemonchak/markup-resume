package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.dshelemonchak.markupresume.template.TemplateRef;
import io.github.dshelemonchak.markupresume.template.TemplateStyles;
import io.github.dshelemonchak.markupresume.template.TemplateStylesResult;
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
    private TemplateStyles templateStyles;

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
    void readsTheCurrentRevisionForASlugAlone() {
        given(resumeRepository.findByOwnerIdAndSlugAndDeletedAtIsNull(ALEX, "senior-angular"))
                .willReturn(Optional.of(seniorAngular(2, "<html>second</html>")));

        assertThat(read("senior-angular")).isEqualTo(new ResumeDocumentResult.Found("<html>second</html>", 2, 2));
    }

    @Test
    void readsTheRevisionAnAddressNames() {
        given(resumeRevisionRepository.findByAddress(ALEX, "senior-angular", 1))
                .willReturn(Optional.of(revisionOf(seniorAngular(2, "<html>second</html>"), 1, "<html>first</html>")));

        assertThat(read("senior-angular@1")).isEqualTo(new ResumeDocumentResult.Found("<html>first</html>", 1, 2));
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
    void answersTheStoredDocumentUntouchedForTheVisualVersion() {
        given(resumeRepository.findByOwnerIdAndSlugAndDeletedAtIsNull(ALEX, "senior-angular"))
                .willReturn(Optional.of(seniorAngular(1, "<html>stored</html>")));

        assertThat(read("senior-angular")).isEqualTo(new ResumeDocumentResult.Found("<html>stored</html>", 1, 1));
        verifyNoInteractions(templateStyles);
    }

    @Test
    void restylesTheDocumentForTheAtsVersion() {
        given(resumeRepository.findByOwnerIdAndSlugAndDeletedAtIsNull(ALEX, "senior-angular"))
                .willReturn(Optional.of(seniorAngular(1, "<html>stored</html>")));
        given(templateStyles.styled("<html>stored</html>", TemplateVariant.ATS))
                .willReturn(new TemplateStylesResult.Styled("<html>ats</html>"));

        assertThat(resumeService.readDocument(ALEX, "senior-angular", TemplateVariant.ATS))
                .isEqualTo(new ResumeDocumentResult.Found("<html>ats</html>", 1, 1));
    }

    @Test
    void answersNoVariantWhenTheTemplateHasNoStylesForTheVersionAsked() {
        given(resumeRepository.findByOwnerIdAndSlugAndDeletedAtIsNull(ALEX, "senior-angular"))
                .willReturn(Optional.of(seniorAngular(1, "<html>stored</html>")));
        given(templateStyles.styled(any(), any()))
                .willReturn(new TemplateStylesResult.Problem("The template has no ATS version."));

        assertThat(resumeService.readDocument(ALEX, "senior-angular", TemplateVariant.ATS))
                .isEqualTo(new ResumeDocumentResult.NoVariant("The template has no ATS version."));
    }

    private ResumeDocumentResult read(String address) {
        return resumeService.readDocument(ALEX, address, TemplateVariant.VISUAL);
    }

    /** A CV whose current revision has this number and document. */
    private static Resume seniorAngular(int number, String html) {
        Resume resume = new Resume(new User(ALEX, "Alex"), "senior-angular", "Senior Angular", CHANGED_AT);
        resume.takeAsCurrent(revisionOf(resume, number, html), "Senior Angular", CHANGED_AT);
        return resume;
    }

    private static ResumeRevision revisionOf(Resume resume, int number, String html) {
        return new ResumeRevision(resume, number, null, RevisionAuthor.USER, html, new TemplateRef("classic", "0.0.4"));
    }
}
