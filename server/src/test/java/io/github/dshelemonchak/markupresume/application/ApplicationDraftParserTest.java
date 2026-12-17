package io.github.dshelemonchak.markupresume.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.application.ApplicationDraftParser.ParsedRow;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ApplicationDraftParserTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);

    private final List<String> problems = new ArrayList<>();

    @Test
    void trimsTextAndTurnsBlankIntoMissing() {
        ParsedRow row = parse(draft("  Acme ", "  ", "2026-03-05"));

        assertThat(row.fields().company()).isEqualTo("Acme");
        assertThat(row.fields().position()).isNull();
        assertThat(row.fields().appliedAt()).isEqualTo(Instant.parse("2026-03-05T00:00:00Z"));
    }

    @Test
    void takesTheCurrentYearWhenTheDateHasNone() {
        assertThat(parse(draft("Acme", "Dev", "03-05")).fields().appliedAt())
                .isEqualTo(Instant.parse("2026-03-05T00:00:00Z"));
    }

    @Test
    void rejectsFutureAndImpossibleDates() {
        assertThat(parse(draft("Acme", "Dev", "2026-12-18"))).isNull();
        assertThat(parse(draft("Acme", "Dev", "12-18"))).isNull();
        assertThat(parse(draft("Acme", "Dev", "02-30"))).isNull();
        assertThat(parse(draft("Acme", "Dev", "5 March"))).isNull();
        assertThat(problems).hasSize(4);
        assertThat(parse(draft("Acme", "Dev", "2026-12-17"))).isNotNull();
    }

    @Test
    void readsTheWireNamesOfStatusesAndRejectsUnknownOnes() {
        assertThat(parse(withStatus("noReply")).fields().status()).isEqualTo(ApplicationStatus.NO_REPLY);
        assertThat(parse(withStatus("saved")).fields().status()).isEqualTo(ApplicationStatus.SAVED);
        assertThat(parse(withStatus("NO_REPLY"))).isNull();
        assertThat(parse(withStatus("ghosted"))).isNull();
        assertThat(problems).hasSize(2);
    }

    @Test
    void requiresACompany() {
        assertThat(parse(draft(" ", "Dev", null))).isNull();
        assertThat(problems).containsExactly("row 1: company is required");
    }

    @Test
    void limitsTextLengths() {
        ApplicationDraft draft = new ApplicationDraft(
                "c".repeat(201),
                "p".repeat(201),
                null,
                null,
                null,
                "s".repeat(501),
                "s".repeat(501),
                "e".repeat(501),
                "n".repeat(5001),
                "m".repeat(5001),
                null,
                null,
                null);

        assertThat(parse(draft)).isNull();
        assertThat(problems).hasSize(7);
        assertThat(parse(new ApplicationDraft(
                        "c".repeat(200),
                        "p".repeat(200),
                        null,
                        null,
                        null,
                        "s".repeat(500),
                        null,
                        null,
                        "n".repeat(5000),
                        "m".repeat(5000),
                        null,
                        null,
                        null)))
                .isNotNull();
    }

    @Test
    void acceptsOnlyHttpAndHttpsUrls() {
        assertThat(parse(withUrl("https://jobs.example/1"))).isNotNull();
        assertThat(parse(withUrl("http://jobs.example/1"))).isNotNull();
        assertThat(parse(withUrl("javascript:alert(1)"))).isNull();
        assertThat(parse(withUrl("ftp://jobs.example/1"))).isNull();
        assertThat(parse(withUrl("not a url"))).isNull();
        assertThat(parse(withUrl("https://" + "a".repeat(2000)))).isNull();
        assertThat(problems).hasSize(4);
    }

    @Test
    void requiresARevisionAddressWithANumber() {
        assertThat(parse(withRevision("senior-angular@3"))).isNotNull();
        assertThat(parse(withRevision("senior-angular"))).isNull();
        assertThat(parse(withRevision("Senior Angular@3"))).isNull();
    }

    @Test
    void checksTheResolution() {
        String id = "6f1c3c8e-5b8e-4f43-9d56-0d0c3f0c9b11";

        assertThat(parse(withResolution("update", id)).resolutionId().toString())
                .isEqualTo(id);
        assertThat(parse(withResolution("skip", null)).resolutionAction()).isEqualTo(ApplicationResolutionAction.SKIP);
        assertThat(parse(withResolution("createAnyway", null)).resolutionAction())
                .isEqualTo(ApplicationResolutionAction.CREATE_ANYWAY);
        assertThat(parse(withResolution("update", null))).isNull();
        assertThat(parse(withResolution("update", "nope"))).isNull();
        assertThat(parse(withResolution("merge", null))).isNull();
        assertThat(problems).hasSize(3);
    }

    @Test
    void numbersRowsFromOneInProblems() {
        ApplicationDraftParser.parse(3, draft("", null, null), TODAY, problems);

        assertThat(problems).containsExactly("row 3: company is required");
    }

    private ParsedRow parse(ApplicationDraft draft) {
        return ApplicationDraftParser.parse(1, draft, TODAY, problems);
    }

    private static ApplicationDraft draft(String company, String position, String appliedAt) {
        return new ApplicationDraft(
                company, position, null, null, appliedAt, null, null, null, null, null, null, null, null);
    }

    private static ApplicationDraft withStatus(String status) {
        return new ApplicationDraft("Acme", null, null, status, null, null, null, null, null, null, null, null, null);
    }

    private static ApplicationDraft withUrl(String url) {
        return new ApplicationDraft("Acme", null, url, null, null, null, null, null, null, null, null, null, null);
    }

    private static ApplicationDraft withRevision(String revision) {
        return new ApplicationDraft("Acme", null, null, null, null, null, null, null, null, null, null, revision, null);
    }

    private static ApplicationDraft withResolution(String action, String id) {
        return new ApplicationDraft(
                "Acme",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                new ApplicationDraft.Resolution(action, id));
    }
}
