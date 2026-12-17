package io.github.dshelemonchak.markupresume.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.application.ApplicationImportResult.Outcome;
import io.github.dshelemonchak.markupresume.application.ApplicationImportResult.Processed;
import io.github.dshelemonchak.markupresume.application.ApplicationImportResult.Rejected;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
class ApplicationImportIT {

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
    void createsRowsWithTheGivenFieldsAndMidnightUtc() {
        ApplicationDraft draft = new ApplicationDraft(
                " Acme ",
                "Dev",
                "https://jobs.example/1",
                "noReply",
                "2026-03-05",
                "Java",
                "5000 EUR",
                "remote",
                "wait",
                "a comment",
                true,
                null,
                null);

        assertThat(outcomes(applicationService.importApplications(alex, List.of(draft))))
                .containsExactly(Outcome.CREATED);

        ApplicationRow stored = applicationService.list(alex).getFirst();
        assertThat(stored.company()).isEqualTo("Acme");
        assertThat(stored.status()).isEqualTo(ApplicationStatus.NO_REPLY);
        assertThat(stored.appliedAt()).isEqualTo(Instant.parse("2026-03-05T00:00:00Z"));
        assertThat(stored.hasLetter()).isTrue();
        assertThat(stored.comment()).isEqualTo("a comment");
        assertThat(stored.nextStep()).isEqualTo("wait");
    }

    @Test
    void importingTheSameRowsAgainIsUnchangedAndWritesNothing() {
        List<ApplicationDraft> rows = List.of(draft("Acme", "Dev", "2026-03-05"), draft("Beta", "Lead", "2026-03-06"));
        applicationService.importApplications(alex, rows);

        assertThat(outcomes(applicationService.importApplications(alex, rows)))
                .containsExactly(Outcome.UNCHANGED, Outcome.UNCHANGED);
        assertThat(applicationService.list(alex)).hasSize(2);
    }

    @Test
    void keyIgnoresCaseButADifferentCaseOfTheCompanyIsAConflict() {
        insert(alex, "ACME", "dev", "2026-03-05T15:30:00Z", null);
        ApplicationDraft same = draft("acme", "Dev", "2026-03-05");

        Processed result = (Processed) applicationService.importApplications(alex, List.of(same));

        assertThat(result.rows().getFirst().outcome()).isEqualTo(Outcome.CONFLICT);
    }

    @Test
    void conflictReturnsBothVersionsAndWritesNothing() {
        applicationService.importApplications(alex, List.of(draft("Acme", "Dev", "2026-03-05")));
        ApplicationDraft changed = new ApplicationDraft(
                "Acme", "Dev", null, "interview", "2026-03-05", null, null, null, null, null, null, null, null);

        Processed result = (Processed) applicationService.importApplications(alex, List.of(changed));

        ApplicationImportResult.Row row = result.rows().getFirst();
        assertThat(row.outcome()).isEqualTo(Outcome.CONFLICT);
        assertThat(row.id())
                .isEqualTo(applicationService.list(alex).getFirst().id().toString());
        assertThat(row.existing().getFirst().status()).isEqualTo(ApplicationStatus.SAVED);
        assertThat(row.submitted()).isEqualTo(changed);
        assertThat(applicationService.list(alex).getFirst().status()).isEqualTo(ApplicationStatus.SAVED);
    }

    @Test
    void rowWithoutPositionOrDateIsUnchangedWhenItsGivenFieldsMatchAStoredRowOfTheCompany() {
        applicationService.importApplications(alex, List.of(draft("Acme", "Dev", "2026-03-05")));

        Processed result = (Processed) applicationService.importApplications(
                alex,
                List.of(
                        draft("acme", null, "2026-03-05"),
                        draft("Acme", "Dev", null),
                        draft("Acme", null, null),
                        draft("Other", null, null)));

        assertThat(outcomes(result))
                .containsExactly(Outcome.UNCHANGED, Outcome.UNCHANGED, Outcome.UNCHANGED, Outcome.CREATED);
        assertThat(applicationService.list(alex)).hasSize(2);
    }

    @Test
    void rowWithoutPositionOrDateIsAmbiguousWhenAGivenFieldDiffersFromEveryStoredRowOfTheCompany() {
        applicationService.importApplications(alex, List.of(draft("Acme", "Dev", "2026-03-05")));

        Processed result = (Processed) applicationService.importApplications(
                alex, List.of(draft("acme", null, "2026-04-01"), draft("Acme", "Lead", null)));

        assertThat(outcomes(result)).containsExactly(Outcome.AMBIGUOUS, Outcome.AMBIGUOUS);
        assertThat(result.rows().getFirst().existing()).hasSize(1);
        assertThat(applicationService.list(alex)).hasSize(1);
    }

    @Test
    void rowUpdatedByResolutionIsSeenByALaterIdenticalRowOfTheSameCall() {
        applicationService.importApplications(alex, List.of(draft("Acme", "Dev", "2026-03-05")));
        String id = applicationService.list(alex).getFirst().id().toString();
        ApplicationDraft update = new ApplicationDraft(
                "Acme",
                "Dev",
                null,
                "offer",
                "2026-03-05",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                new ApplicationDraft.Resolution("update", id));
        ApplicationDraft same = new ApplicationDraft(
                "Acme", "Dev", null, "offer", "2026-03-05", null, null, null, null, null, null, null, null);

        assertThat(outcomes(applicationService.importApplications(alex, List.of(update, same))))
                .containsExactly(Outcome.UPDATED, Outcome.UNCHANGED);
    }

    @Test
    void twoConcurrentImportsOfTheSameNewRowsCreateNoDuplicates() throws Exception {
        List<ApplicationDraft> rows = List.of(draft("Acme", "Dev", "2026-03-05"), draft("Beta", "Lead", "2026-03-06"));
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<ApplicationImportResult>> imports = new ArrayList<>();
            for (int thread = 0; thread < 2; thread++) {
                imports.add(pool.submit(() -> {
                    start.await();
                    return applicationService.importApplications(alex, rows);
                }));
            }
            start.countDown();
            List<Outcome> all = new ArrayList<>();
            for (Future<ApplicationImportResult> done : imports) {
                all.addAll(outcomes(done.get(30, TimeUnit.SECONDS)));
            }
            assertThat(all)
                    .containsExactlyInAnyOrder(Outcome.CREATED, Outcome.CREATED, Outcome.UNCHANGED, Outcome.UNCHANGED);
        } finally {
            pool.shutdownNow();
        }
        assertThat(applicationService.list(alex)).hasSize(2);
    }

    @Test
    void resolutionUpdateChangesOnlyTheGivenFields() {
        applicationService.importApplications(alex, List.of(draft("Acme", "Dev", "2026-03-05")));
        String id = applicationService.list(alex).getFirst().id().toString();
        ApplicationDraft update = new ApplicationDraft(
                "Acme",
                "Dev",
                null,
                "offer",
                "2026-03-05",
                null,
                null,
                null,
                "sign",
                null,
                null,
                null,
                new ApplicationDraft.Resolution("update", id));

        assertThat(outcomes(applicationService.importApplications(alex, List.of(update))))
                .containsExactly(Outcome.UPDATED);

        ApplicationRow stored = applicationService.list(alex).getFirst();
        assertThat(stored.status()).isEqualTo(ApplicationStatus.OFFER);
        assertThat(stored.nextStep()).isEqualTo("sign");
        assertThat(stored.position()).isEqualTo("Dev");
    }

    @Test
    void resolutionSkipWritesNothingAndCreateAnywayAddsADuplicate() {
        applicationService.importApplications(alex, List.of(draft("Acme", "Dev", "2026-03-05")));

        Processed result = (Processed) applicationService.importApplications(
                alex,
                List.of(
                        withResolution(draft("Acme", "Dev", "2026-03-05"), "skip", null),
                        withResolution(draft("Acme", "Dev", "2026-03-05"), "createAnyway", null)));

        assertThat(outcomes(result)).containsExactly(Outcome.SKIPPED, Outcome.CREATED);
        assertThat(applicationService.list(alex)).hasSize(2);
    }

    @Test
    void resolutionUpdateOfSomeoneElsesOrDeletedApplicationRejectsTheCall() {
        UUID others = insert(sam, "Theirs", "Dev", "2026-03-05T00:00:00Z", null);
        UUID deleted = insert(alex, "Gone", "Dev", "2026-03-05T00:00:00Z", "2026-03-06T00:00:00Z");

        for (UUID id : List.of(others, deleted, UUID.randomUUID())) {
            ApplicationImportResult result = applicationService.importApplications(
                    alex,
                    List.of(
                            draft("Fresh", "Dev", "2026-03-01"),
                            withResolution(draft("Acme", "Dev", "2026-03-05"), "update", id.toString())));

            assertThat(result).isInstanceOf(Rejected.class);
        }
        assertThat(applicationService.list(alex)).isEmpty();
        assertThat(jdbc.queryForObject("select company_name from applications where id = ?", String.class, others))
                .isEqualTo("Theirs");
    }

    @Test
    void ownersDoNotSeeEachOthersRows() {
        applicationService.importApplications(sam, List.of(draft("Acme", "Dev", "2026-03-05")));

        assertThat(outcomes(applicationService.importApplications(alex, List.of(draft("Acme", "Dev", "2026-03-05")))))
                .containsExactly(Outcome.CREATED);
        assertThat(applicationService.list(sam)).hasSize(1);
        assertThat(applicationService.list(alex)).hasSize(1);
    }

    @Test
    void softDeletedRowsAreIgnored() {
        insert(alex, "Acme", "Dev", "2026-03-05T00:00:00Z", "2026-03-06T00:00:00Z");

        assertThat(outcomes(applicationService.importApplications(alex, List.of(draft("Acme", "Dev", "2026-03-05")))))
                .containsExactly(Outcome.CREATED);
    }

    @Test
    void sameRowTwiceInOneCallIsCreatedOnceThenUnchanged() {
        ApplicationDraft row = draft("Acme", "Dev", "2026-03-05");

        assertThat(outcomes(applicationService.importApplications(alex, List.of(row, row))))
                .containsExactly(Outcome.CREATED, Outcome.UNCHANGED);
    }

    @Test
    void oneInvalidRowRejectsTheWholeCallAndListsEveryProblem() {
        ApplicationImportResult result = applicationService.importApplications(
                alex,
                List.of(
                        draft("Fine", "Dev", "2026-03-05"),
                        draft(" ", "Dev", "2026-03-05"),
                        draft("Late", "Dev", "2999-01-01")));

        assertThat(result)
                .isEqualTo(new Rejected(
                        List.of("row 2: company is required", "row 3: appliedAt 2999-01-01 is in the future")));
        assertThat(applicationService.list(alex)).isEmpty();
    }

    @Test
    void formatProblemsAndAMissingSentRevisionAreListedTogether() {
        ApplicationImportResult result = applicationService.importApplications(
                alex, List.of(draft(" ", "Dev", "2026-03-05"), withRevision("nobody@3")));

        assertThat(result)
                .isEqualTo(
                        new Rejected(List.of("row 1: company is required", "row 2: there is no CV revision nobody@3")));
    }

    @Test
    void dateWithoutYearTakesTheServersCurrentYearAndAFutureDateIsRejected() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate tomorrow = today.plusDays(1);

        applicationService.importApplications(alex, List.of(draft("Acme", "Dev", "01-01")));

        assertThat(applicationService.list(alex).getFirst().appliedAt())
                .isEqualTo(LocalDate.of(today.getYear(), 1, 1).atStartOfDay().toInstant(ZoneOffset.UTC));
        assertThat(applicationService.importApplications(
                        alex,
                        List.of(draft(
                                "Soon",
                                "Dev",
                                String.format("%02d-%02d", tomorrow.getMonthValue(), tomorrow.getDayOfMonth())))))
                .isInstanceOf(tomorrow.getYear() == today.getYear() ? Rejected.class : Processed.class);
    }

    @Test
    void rejectsMoreThanTheRowLimitAndAnEmptyCall() {
        List<ApplicationDraft> tooMany = new ArrayList<>();
        for (int index = 0; index <= ApplicationService.MAX_ROWS_PER_IMPORT; index++) {
            tooMany.add(draft("Company " + index, "Dev", "2026-03-05"));
        }

        assertThat(applicationService.importApplications(alex, tooMany)).isInstanceOf(Rejected.class);
        assertThat(applicationService.importApplications(alex, List.of())).isInstanceOf(Rejected.class);
        assertThat(applicationService.list(alex)).isEmpty();
    }

    @Test
    void refusesToPassTheLimitPerOwnerAndWritesNothingOfThatCall() {
        jdbc.update("""
                insert into applications (owner_id, company_name)
                select ?, 'Company ' || n from generate_series(1, ?) n
                """, alex, ApplicationService.MAX_APPLICATIONS_PER_USER - 1);

        ApplicationImportResult result = applicationService.importApplications(
                alex, List.of(draft("One", "Dev", "2026-03-05"), draft("Two", "Dev", "2026-03-05")));

        assertThat(result).isInstanceOf(Rejected.class);
        assertThat(applicationService.list(alex)).hasSize(ApplicationService.MAX_APPLICATIONS_PER_USER - 1);
        assertThat(outcomes(applicationService.importApplications(alex, List.of(draft("One", "Dev", "2026-03-05")))))
                .containsExactly(Outcome.CREATED);
    }

    @Test
    void unchangedRowsStillWorkWhenTheOwnerIsAtTheLimit() {
        jdbc.update("""
                insert into applications (owner_id, company_name)
                select ?, 'Company ' || n from generate_series(1, ?) n
                """, alex, ApplicationService.MAX_APPLICATIONS_PER_USER);
        insert(alex, "Acme", "Dev", "2026-03-05T00:00:00Z", null);
        jdbc.update("update applications set deleted_at = now() where company_name = 'Company 1'");

        assertThat(outcomes(applicationService.importApplications(alex, List.of(draft("Acme", "Dev", "2026-03-05")))))
                .containsExactly(Outcome.UNCHANGED);
    }

    @Test
    void sentRevisionMustExistForTheOwner() {
        storeResumeWithRevision(alex, "senior-angular");
        storeResumeWithRevision(sam, "sams-cv");

        assertThat(applicationService.importApplications(alex, List.of(withRevision("sams-cv@1"))))
                .isInstanceOf(Rejected.class);
        assertThat(applicationService.importApplications(alex, List.of(withRevision("senior-angular@9"))))
                .isInstanceOf(Rejected.class);
        assertThat(applicationService.list(alex)).isEmpty();

        assertThat(outcomes(applicationService.importApplications(alex, List.of(withRevision("senior-angular@1")))))
                .containsExactly(Outcome.CREATED);
        assertThat(applicationService.list(alex).getFirst().sentRevision()).isEqualTo("senior-angular@1");
        assertThat(outcomes(applicationService.importApplications(alex, List.of(withRevision("senior-angular@1")))))
                .containsExactly(Outcome.UNCHANGED);
    }

    private static List<Outcome> outcomes(ApplicationImportResult result) {
        return ((Processed) result)
                .rows().stream().map(ApplicationImportResult.Row::outcome).toList();
    }

    private static ApplicationDraft draft(String company, String position, String appliedAt) {
        return new ApplicationDraft(
                company, position, null, null, appliedAt, null, null, null, null, null, null, null, null);
    }

    private static ApplicationDraft withResolution(ApplicationDraft draft, String action, String id) {
        return new ApplicationDraft(
                draft.company(),
                draft.position(),
                draft.vacancyUrl(),
                draft.status(),
                draft.appliedAt(),
                draft.stack(),
                draft.salaryText(),
                draft.employmentNote(),
                draft.nextStep(),
                draft.comment(),
                draft.hasLetter(),
                draft.sentRevision(),
                new ApplicationDraft.Resolution(action, id));
    }

    private static ApplicationDraft withRevision(String revision) {
        return new ApplicationDraft(
                "Acme", "Dev", null, null, "2026-03-05", null, null, null, null, null, null, revision, null);
    }

    private UUID insert(UUID owner, String company, String position, String appliedAt, String deletedAt) {
        return jdbc.queryForObject("""
                insert into applications (owner_id, company_name, "position", applied_at, deleted_at)
                values (?, ?, ?, ?::timestamptz, ?::timestamptz)
                returning id
                """, UUID.class, owner, company, position, appliedAt, deletedAt);
    }

    private void storeResumeWithRevision(UUID owner, String slug) {
        UUID resumeId = UUID.randomUUID();
        UUID revisionId = UUID.randomUUID();
        transactionTemplate.executeWithoutResult(status -> {
            jdbc.update("""
                insert into resumes (id, owner_id, slug, title, current_revision_id, updated_at)
                values (?, ?, ?, 'Title', ?, now())
                """, resumeId, owner, slug, revisionId);
            jdbc.update("""
                insert into resume_revisions (id, resume_id, number, author, kind, content, content_bytes,
                    template_name, template_version)
                values (?, ?, 1, 'system', 'write', '{}', 2, 'classic', '1.0.0')
                """, revisionId, resumeId);
        });
    }
}
