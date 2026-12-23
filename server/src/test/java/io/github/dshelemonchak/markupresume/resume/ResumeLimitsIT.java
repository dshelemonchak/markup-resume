package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@Testcontainers
class ResumeLimitsIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    private static final int MAX_REVISION_BYTES = 2 * 1024 * 1024;

    @Autowired
    ResumeService resumeService;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoSpyBean
    ResumeDocumentValidator validator;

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
    void validatesWithoutATransactionOrAConnectionAndStoresInOne() {
        List<Object> seenWhileValidating = new ArrayList<>();
        doAnswer(call -> {
                    seenWhileValidating.add(TransactionSynchronizationManager.isActualTransactionActive());
                    seenWhileValidating.add(TransactionSynchronizationManager.getResourceMap());
                    return call.callRealMethod();
                })
                .when(validator)
                .validate(anyString());

        assertThat(create("senior-angular")).isEqualTo(new ResumeCreateResult.Created());
        assertThat(resumeService.saveDocument(alex, "senior-angular", changed("Alexa"), RevisionAuthor.CLAUDE))
                .isInstanceOf(ResumeSaveResult.Saved.class);

        assertThat(seenWhileValidating).containsExactly(false, Map.of(), false, Map.of());
        assertThat(countOf("resume_revisions")).isEqualTo(2);
    }

    @Test
    void createsTheHundredthCvAndRefusesTheHundredFirstCountingTrashedOnes() {
        IntStream.rangeClosed(1, 99).forEach(n -> seedCv("seeded-" + n, List.of(1)));
        jdbc.update("update resumes set deleted_at = now() where slug = 'seeded-1'");

        assertThat(create("hundredth")).isEqualTo(new ResumeCreateResult.Created());
        assertThat(create("hundred-first")).isEqualTo(new ResumeLimitReached.TooManyResumes(100));

        assertThat(countOf("resumes")).isEqualTo(100);
        assertThat(jdbc.queryForObject("select count(*) from resumes where slug = 'hundred-first'", int.class))
                .isZero();
    }

    @Test
    void writesTheHundredthRevisionAndRefusesTheNextOneByAnyAddress() {
        create("senior-angular");
        jdbc.update("""
                insert into resume_revisions
                    (resume_id, number, author, kind, content, content_bytes, template_name, template_version)
                select id, n, 'claude', 'write', '{}', 2, 'classic', '1.0.0' from resumes, generate_series(2, 99) n
                """);

        assertThat(resumeService.saveDocument(alex, "senior-angular", changed("Alexa"), RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeSaveResult.Saved("senior-angular", 100, 1, true));
        assertThat(resumeService.saveDocument(alex, "senior-angular", changed("Alexis"), RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeLimitReached.TooManyRevisions(100));
        assertThat(resumeService.saveDocument(alex, "senior-angular@1", exampleDocument, RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeLimitReached.TooManyRevisions(100));

        assertThat(countOf("resume_revisions")).isEqualTo(100);
    }

    @Test
    void storesADocumentThatFillsTheBudgetExactlyAndRefusesOneByteMore() {
        create("senior-angular");
        long documentBytes = storedBytes();
        long padding = ResumeService.MAX_STORAGE_BYTES_PER_USER - 2 * documentBytes;
        seedCv("padding", chunksOf(padding + 1));

        assertThat(resumeService.saveDocument(alex, "senior-angular@1", exampleDocument, RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeLimitReached.StorageFull(
                        documentBytes + padding + 1, ResumeService.MAX_STORAGE_BYTES_PER_USER));
        assertThat(create("second")).isInstanceOf(ResumeLimitReached.StorageFull.class);
        assertThat(countOf("resumes")).isEqualTo(2);

        jdbc.update("update resume_revisions set content_bytes = content_bytes - 1 where number = 1 and resume_id ="
                + " (select id from resumes where slug = 'padding')");
        assertThat(resumeService.saveDocument(alex, "senior-angular@1", exampleDocument, RevisionAuthor.CLAUDE))
                .isEqualTo(new ResumeSaveResult.Saved("senior-angular", 2, 1, true));
        assertThat(storedBytes()).isEqualTo(ResumeService.MAX_STORAGE_BYTES_PER_USER);
    }

    @Test
    void createsExactlyOneCvWhenParallelCreatesRaceForTheLastPlace() throws Exception {
        IntStream.rangeClosed(1, 99).forEach(n -> seedCv("seeded-" + n, List.of(1)));

        List<Object> results = inParallel(IntStream.rangeClosed(1, 6)
                .<Callable<Object>>mapToObj(n -> () -> create("racing-" + n))
                .toList());

        assertThat(results).filteredOn(new ResumeCreateResult.Created()::equals).hasSize(1);
        assertThat(results)
                .filteredOn(new ResumeLimitReached.TooManyResumes(100)::equals)
                .hasSize(5);
        assertThat(countOf("resumes")).isEqualTo(100);
    }

    @Test
    void neverGoesOverTheBudgetWhenParallelWritesRaceForTheLastBytes() throws Exception {
        create("senior-angular");
        long documentBytes = storedBytes();
        List<String> targets = List.of("target-1", "target-2", "target-3");
        targets.forEach(slug -> seedCv(slug, List.of(1)));
        seedCv("padding", chunksOf(ResumeService.MAX_STORAGE_BYTES_PER_USER - 2 * documentBytes - targets.size()));

        List<Callable<Object>> writes = new ArrayList<>();
        targets.forEach(slug ->
                writes.add(() -> resumeService.saveDocument(alex, slug, exampleDocument, RevisionAuthor.CLAUDE)));
        writes.add(() -> resumeService.saveDocument(alex, "senior-angular@1", exampleDocument, RevisionAuthor.CLAUDE));
        List<Object> results = inParallel(writes);

        assertThat(results).filteredOn(ResumeSaveResult.Saved.class::isInstance).hasSize(1);
        assertThat(results)
                .filteredOn(ResumeLimitReached.StorageFull.class::isInstance)
                .hasSize(3);
        assertThat(storedBytes()).isLessThanOrEqualTo(ResumeService.MAX_STORAGE_BYTES_PER_USER);
    }

    @Test
    void savesExactlyOneOfTwoParallelEditsOfTheSameRevision() throws Exception {
        create("senior-angular");

        for (int seen = 1; seen <= 5; seen++) {
            int current = seen;
            List<Object> results = inParallel(List.of(
                    () -> resumeService.saveEdit(alex, "senior-angular", current, current, changed("Sam " + current)),
                    () -> resumeService.saveEdit(alex, "senior-angular", current, current, changed("Kim " + current))));

            assertThat(results)
                    .filteredOn(ResumeSaveResult.Saved.class::isInstance)
                    .hasSize(1);
            assertThat(results)
                    .filteredOn(new ResumeEditResult.Conflict(current + 1, RevisionAuthor.USER)::equals)
                    .hasSize(1);
        }
        assertThat(countOf("resume_revisions")).isEqualTo(6);
    }

    @Test
    void neverReplacesARevisionTheEditorHasNotSeenWhenRacingAWrite() throws Exception {
        create("senior-angular");

        for (int round = 0; round < 5; round++) {
            int seen = countOf("resume_revisions");
            String mine = changed("Sam " + round);
            String theirs = changed("Kim " + round);

            List<Object> results = inParallel(List.of(
                    () -> resumeService.saveEdit(alex, "senior-angular", seen, seen, mine),
                    () -> resumeService.saveDocument(alex, "senior-angular", theirs, RevisionAuthor.CLAUDE)));

            if (results.get(0) instanceof ResumeSaveResult.Saved edit) {
                assertThat(edit.number()).isEqualTo(seen + 1);
                assertThat(results.get(1))
                        .isEqualTo(new ResumeSaveResult.Saved("senior-angular", seen + 2, seen + 1, true));
            } else {
                assertThat(results.get(0)).isEqualTo(new ResumeEditResult.Conflict(seen + 1, RevisionAuthor.CLAUDE));
            }
        }
    }

    @Test
    void refusesAnEditPastTheHundredthRevision() {
        create("senior-angular");
        jdbc.update("""
                insert into resume_revisions
                    (resume_id, number, author, kind, content, content_bytes, template_name, template_version)
                select id, n, 'claude', 'write', '{}', 2, 'classic', '1.0.0' from resumes, generate_series(2, 100) n
                """);

        assertThat(resumeService.saveEdit(alex, "senior-angular", 1, 1, changed("Alexa")))
                .isEqualTo(new ResumeLimitReached.TooManyRevisions(100));
        assertThat(countOf("resume_revisions")).isEqualTo(100);
    }

    private ResumeCreateResult create(String slug) {
        return resumeService.createDocument(alex, slug, exampleDocument, RevisionAuthor.CLAUDE);
    }

    private String changed(String name) {
        return exampleDocument.replace("Alex Morgan", name + " Morgan");
    }

    private long storedBytes() {
        return jdbc.queryForObject("select coalesce(sum(content_bytes), 0) from resume_revisions", long.class);
    }

    private int countOf(String table) {
        return jdbc.queryForObject("select count(*) from " + table, int.class);
    }

    private static List<Integer> chunksOf(long bytes) {
        List<Integer> sizes = new ArrayList<>();
        for (long left = bytes; left > 0; left -= MAX_REVISION_BYTES) {
            sizes.add((int) Math.min(left, MAX_REVISION_BYTES));
        }
        return sizes;
    }

    private void seedCv(String slug, List<Integer> revisionSizes) {
        String sizes = revisionSizes.stream().map(String::valueOf).collect(Collectors.joining(",", "{", "}"));
        jdbc.update("""
                with resume as (
                    insert into resumes (owner_id, slug, title, current_revision_id)
                    values (?, ?, ?, gen_random_uuid())
                    returning id, current_revision_id
                )
                insert into resume_revisions
                    (id, resume_id, number, author, kind, content, content_bytes, template_name, template_version)
                select case when size.number = 1 then resume.current_revision_id else gen_random_uuid() end,
                    resume.id, size.number, 'claude', 'write', '{}', size.bytes, 'classic', '1.0.0'
                from resume, unnest(?::int[]) with ordinality as size(bytes, number)
                """, alex, slug, slug, sizes);
    }

    private static List<Object> inParallel(List<Callable<Object>> tasks) throws Exception {
        try (ExecutorService executor = Executors.newFixedThreadPool(tasks.size())) {
            List<Object> results = new ArrayList<>();
            for (Future<Object> future : executor.invokeAll(tasks)) {
                results.add(future.get());
            }
            return results;
        }
    }
}
