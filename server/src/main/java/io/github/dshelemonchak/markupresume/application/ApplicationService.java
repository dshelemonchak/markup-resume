package io.github.dshelemonchak.markupresume.application;

import io.github.dshelemonchak.markupresume.application.ApplicationDraftParser.ParsedRow;
import io.github.dshelemonchak.markupresume.application.ApplicationImportResult.Outcome;
import io.github.dshelemonchak.markupresume.events.ApplicationsChanged;
import io.github.dshelemonchak.markupresume.resume.ResumeAddress;
import io.github.dshelemonchak.markupresume.resume.ResumeRevision;
import io.github.dshelemonchak.markupresume.resume.ResumeRevisionRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

@Service
@Transactional(readOnly = true)
public class ApplicationService {

    public static final int MAX_APPLICATIONS_PER_USER = 1000;
    public static final int MAX_ROWS_PER_IMPORT = 100;

    private final ApplicationRepository applicationRepository;
    private final ResumeRevisionRepository resumeRevisionRepository;
    private final EntityManager entityManager;
    private final Clock clock;
    private final ApplicationEventPublisher changes;

    ApplicationService(
            ApplicationRepository applicationRepository,
            ResumeRevisionRepository resumeRevisionRepository,
            EntityManager entityManager,
            Clock clock,
            ApplicationEventPublisher changes) {
        this.applicationRepository = applicationRepository;
        this.resumeRevisionRepository = resumeRevisionRepository;
        this.entityManager = entityManager;
        this.clock = clock;
        this.changes = changes;
    }

    public List<ApplicationRow> list(UUID ownerId) {
        return applicationRepository.listRowsByOwnerId(ownerId);
    }

    @Transactional
    public ApplicationImportResult importApplications(UUID ownerId, List<ApplicationDraft> drafts) {
        if (drafts.isEmpty() || drafts.size() > MAX_ROWS_PER_IMPORT) {
            return new ApplicationImportResult.Rejected(
                    List.of("Give between 1 and " + MAX_ROWS_PER_IMPORT + " rows per call; got " + drafts.size()));
        }
        applicationRepository.findAndLockOwner(ownerId).orElseThrow();
        List<ApplicationRow> working = new ArrayList<>(applicationRepository.listRowsByOwnerId(ownerId));
        List<String> problems = new ArrayList<>();
        LocalDate today = LocalDate.now(clock);
        List<ParsedRow> parsed = new ArrayList<>();
        for (int index = 0; index < drafts.size(); index++) {
            ParsedRow row = ApplicationDraftParser.parse(index + 1, drafts.get(index), today, problems);
            if (row != null) {
                parsed.add(row);
            }
        }
        List<ParsedRow> resolved = withSentRevisions(ownerId, parsed, working, problems);
        if (!problems.isEmpty()) {
            return new ApplicationImportResult.Rejected(problems);
        }
        Instant now = clock.instant();
        List<ApplicationImportResult.Row> results = new ArrayList<>();
        for (ParsedRow row : resolved) {
            Optional<ApplicationImportResult.Row> result = handle(ownerId, row, working, now);
            if (result.isEmpty()) {
                TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
                return new ApplicationImportResult.Rejected(List.of("You already have " + working.size()
                        + " applications; the maximum is " + MAX_APPLICATIONS_PER_USER + ". Nothing was written."));
            }
            results.add(result.get());
        }
        if (results.stream().anyMatch(row -> row.outcome() == Outcome.CREATED || row.outcome() == Outcome.UPDATED)) {
            changes.publishEvent(new ApplicationsChanged(ownerId));
        }
        return new ApplicationImportResult.Processed(results);
    }

    private List<ParsedRow> withSentRevisions(
            UUID ownerId, List<ParsedRow> parsed, List<ApplicationRow> owned, List<String> problems) {
        Set<UUID> ownedIds = owned.stream().map(ApplicationRow::id).collect(Collectors.toSet());
        List<ParsedRow> resolved = new ArrayList<>();
        for (ParsedRow row : parsed) {
            ApplicationFields fields = row.fields();
            if (row.resolutionId() != null && !ownedIds.contains(row.resolutionId())) {
                problems.add("row " + row.number() + ": resolution.id is not one of your applications");
            }
            if (fields.sentRevision() != null) {
                ResumeAddress address =
                        ResumeAddress.parse(fields.sentRevision()).orElseThrow();
                Optional<ResumeRevision> revision = resumeRevisionRepository.findByAddress(
                        ownerId, address.slug(), address.number().getAsInt());
                if (revision.isEmpty()) {
                    problems.add("row " + row.number() + ": there is no CV revision " + fields.sentRevision());
                    continue;
                }
                fields = fields.sentTo(
                        revision.get().getResume().getId(), revision.get().getId());
            }
            resolved.add(new ParsedRow(row.number(), row.draft(), fields, row.resolutionAction(), row.resolutionId()));
        }
        return resolved;
    }

    private Optional<ApplicationImportResult.Row> handle(
            UUID ownerId, ParsedRow row, List<ApplicationRow> working, Instant now) {
        ApplicationFields fields = row.fields();
        if (row.resolutionAction() == ApplicationResolutionAction.SKIP) {
            return Optional.of(answer(row, Outcome.SKIPPED, null, List.of()));
        }
        if (row.resolutionAction() == ApplicationResolutionAction.UPDATE) {
            Application application =
                    applicationRepository.findById(row.resolutionId()).orElseThrow();
            application.changeTo(fields, now);
            working.clear();
            working.addAll(applicationRepository.listRowsByOwnerId(ownerId));
            return Optional.of(answer(row, Outcome.UPDATED, application.getId(), List.of()));
        }
        if (row.resolutionAction() == ApplicationResolutionAction.CREATE_ANYWAY) {
            return create(ownerId, row, working, now);
        }
        if (fields.canBeMatchedByKey()) {
            List<ApplicationRow> sameKey =
                    working.stream().filter(fields::sameKeyAs).toList();
            if (sameKey.isEmpty()) {
                return create(ownerId, row, working, now);
            }
            Optional<ApplicationRow> identical =
                    sameKey.stream().filter(fields::sameContentAs).findFirst();
            if (identical.isPresent()) {
                return Optional.of(
                        answer(row, Outcome.UNCHANGED, identical.get().id(), List.of()));
            }
            return Optional.of(answer(row, Outcome.CONFLICT, sameKey.getFirst().id(), List.of(sameKey.getFirst())));
        }
        List<ApplicationRow> sameCompany =
                working.stream().filter(fields::sameCompanyAs).toList();
        if (sameCompany.isEmpty()) {
            return create(ownerId, row, working, now);
        }
        Optional<ApplicationRow> matching =
                sameCompany.stream().filter(fields::providedFieldsMatch).findFirst();
        if (matching.isPresent()) {
            return Optional.of(answer(row, Outcome.UNCHANGED, matching.get().id(), List.of()));
        }
        return Optional.of(answer(row, Outcome.AMBIGUOUS, null, sameCompany));
    }

    private Optional<ApplicationImportResult.Row> create(
            UUID ownerId, ParsedRow row, List<ApplicationRow> working, Instant now) {
        if (working.size() >= MAX_APPLICATIONS_PER_USER) {
            return Optional.empty();
        }
        Application application = Application.createdFrom(ownerId, row.fields(), now);
        entityManager.persist(application);
        working.add(ApplicationRow.createdFrom(application.getId(), row.fields(), now));
        return Optional.of(answer(row, Outcome.CREATED, application.getId(), List.of()));
    }

    private static ApplicationImportResult.Row answer(
            ParsedRow row, Outcome outcome, UUID id, List<ApplicationRow> existing) {
        boolean asksUser = outcome == Outcome.CONFLICT || outcome == Outcome.AMBIGUOUS;
        return new ApplicationImportResult.Row(
                row.number(),
                outcome,
                id == null ? null : id.toString(),
                existing.stream().map(ApplicationView::of).toList(),
                asksUser ? row.draft() : null);
    }
}
