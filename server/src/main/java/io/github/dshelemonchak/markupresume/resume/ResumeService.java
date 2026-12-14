package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.events.ResumeChanged;
import io.github.dshelemonchak.markupresume.template.MetaTags;
import io.github.dshelemonchak.markupresume.template.TemplateStyles;
import io.github.dshelemonchak.markupresume.template.TemplateStylesResult;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import io.github.dshelemonchak.markupresume.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What the API and MCP do with one owner's CVs: list them, read a document in the version asked for, write the
 * next revision, create a CV and pin one.
 */
@Service
@Transactional(readOnly = true)
public class ResumeService {

    /** Upper bound for one document, in UTF-8 bytes. Real CVs are tens of kilobytes; this stops runaway output. */
    public static final int MAX_DOCUMENT_BYTES = 256 * 1024;

    private final ResumeRepository resumeRepository;
    private final ResumeRevisionRepository resumeRevisionRepository;
    private final UserRepository userRepository;
    private final TemplateStyles templateStyles;
    private final ResumeDocumentValidator validator;
    private final Clock clock;

    /** New rows go in with persist: save would read the id we gave as a sign the row is already there. */
    private final EntityManager entityManager;

    private final ApplicationEventPublisher changes;

    ResumeService(
            ResumeRepository resumeRepository,
            ResumeRevisionRepository resumeRevisionRepository,
            UserRepository userRepository,
            TemplateStyles templateStyles,
            ResumeDocumentValidator validator,
            Clock clock,
            EntityManager entityManager,
            ApplicationEventPublisher changes) {
        this.resumeRepository = resumeRepository;
        this.resumeRevisionRepository = resumeRevisionRepository;
        this.userRepository = userRepository;
        this.templateStyles = templateStyles;
        this.validator = validator;
        this.clock = clock;
        this.entityManager = entityManager;
        this.changes = changes;
    }

    /** The owner's CVs, most recently changed first. */
    public List<ResumeSummary> list(UUID ownerId) {
        Map<UUID, List<Tag>> tagsByResumeId = new HashMap<>();
        for (ResumeTagRow row : resumeRepository.listTagRowsByOwnerId(ownerId)) {
            tagsByResumeId
                    .computeIfAbsent(row.resumeId(), id -> new ArrayList<>())
                    .add(row.tag());
        }
        return resumeRepository.listRowsByOwnerId(ownerId).stream()
                .map(row -> new ResumeSummary(
                        row.slug(),
                        row.title(),
                        row.revision(),
                        row.updatedAt(),
                        row.pinnedAt() != null,
                        ResumeSummary.labelsOf(tagsByResumeId.getOrDefault(row.id(), List.of()))))
                .toList();
    }

    /**
     * The document of one revision of a CV: "senior-angular" for the current revision, "senior-angular@7" for
     * another. The address comes from outside (the URL), so it is validated here.
     */
    public ResumeDocumentResult readDocument(UUID ownerId, String address, TemplateVariant variant) {
        Optional<ResumeAddress> parsed = ResumeAddress.parse(address);
        if (parsed.isEmpty()) {
            return new ResumeDocumentResult.InvalidSlug();
        }
        Optional<ResumeRevision> revision = storedRevision(ownerId, parsed.get());
        if (revision.isEmpty()) {
            return new ResumeDocumentResult.NotFound();
        }
        return document(revision.get(), variant);
    }

    /**
     * Writes the next revision of an existing CV. "senior-angular" builds on the current revision, and a document
     * identical to it writes nothing. "senior-angular@7" builds on revision 7, which the user asked for, and
     * always writes a new revision.
     */
    @Transactional
    public ResumeSaveResult saveDocument(UUID ownerId, String address, String html, RevisionAuthor author) {
        Optional<ResumeAddress> parsed = ResumeAddress.parse(address);
        if (parsed.isEmpty()) {
            return new ResumeRejection.InvalidSlug();
        }
        return switch (checkIncomingDocument(parsed.get().slug(), html)) {
            case ResumeRejection rejection -> rejection;
            case CheckedResumeDocument.Ready ready -> writeNextRevision(ownerId, parsed.get(), ready, author);
        };
    }

    /** Stores a new CV under a new slug, with the same checks as a write; never replaces an existing CV. */
    @Transactional
    public ResumeCreateResult createDocument(UUID ownerId, String slug, String html, RevisionAuthor author) {
        return switch (checkIncomingDocument(slug, html)) {
            case ResumeRejection rejection -> rejection;
            case CheckedResumeDocument.Ready ready -> createResume(ownerId, slug, ready, author);
        };
    }

    /**
     * Pins a CV, or unpins it when it is pinned. Pinning only orders the owner's list: it writes no revision and
     * does not count as a change to the CV.
     */
    @Transactional
    public ResumePinResult togglePin(UUID ownerId, String slug) {
        if (!ResumeAddress.isSlug(slug)) {
            return new ResumePinResult.InvalidSlug();
        }
        Optional<Resume> found = resumeRepository.findAndLockByOwnerIdAndSlug(ownerId, slug);
        if (found.isEmpty()) {
            return new ResumePinResult.NotFound();
        }
        boolean pinned = found.get().togglePinned(clock.instant());
        changes.publishEvent(new ResumeChanged(ownerId));
        return new ResumePinResult.Pinned(pinned);
    }

    @Transactional
    public ResumeTagsResult replaceTags(UUID ownerId, List<TagAssignment> assignments) {
        if (assignments.isEmpty()) {
            return new ResumeTagsResult.Empty();
        }
        Set<String> slugs = new TreeSet<>();
        for (TagAssignment assignment : assignments) {
            if (!ResumeAddress.isSlug(assignment.slug())) {
                return new ResumeTagsResult.InvalidSlug(assignment.slug());
            }
            if (!slugs.add(assignment.slug())) {
                return new ResumeTagsResult.DuplicateSlug(assignment.slug());
            }
            for (String label : assignment.tags()) {
                if (Tag.parse(label).isEmpty()) {
                    return new ResumeTagsResult.UnknownTag(label);
                }
            }
        }
        Map<String, Resume> locked = new TreeMap<>();
        for (String slug : slugs) {
            Optional<Resume> found = resumeRepository.findAndLockByOwnerIdAndSlug(ownerId, slug);
            if (found.isEmpty()) {
                return new ResumeTagsResult.NotFound(slug);
            }
            locked.put(slug, found.get());
        }
        for (TagAssignment assignment : assignments) {
            Set<Tag> replacement = EnumSet.noneOf(Tag.class);
            assignment.tags().forEach(label -> replacement.add(Tag.parse(label).orElseThrow()));
            locked.get(assignment.slug()).replaceTags(replacement);
        }
        changes.publishEvent(new ResumeChanged(ownerId));
        Map<UUID, Integer> revisionByResumeId = new HashMap<>();
        resumeRepository
                .findCurrentRevisionNumbersByIds(
                        locked.values().stream().map(Resume::getId).toList())
                .forEach(row -> revisionByResumeId.put(row.resumeId(), row.revision()));
        return new ResumeTagsResult.Replaced(locked.values().stream()
                .map(resume -> ResumeSummary.of(resume, revisionByResumeId.get(resume.getId())))
                .toList());
    }

    private ResumeSaveResult writeNextRevision(
            UUID ownerId, ResumeAddress address, CheckedResumeDocument.Ready ready, RevisionAuthor author) {
        Optional<Resume> found = resumeRepository.findAndLockByOwnerIdAndSlug(ownerId, address.slug());
        if (found.isEmpty()) {
            return new ResumeSaveResult.NotFound();
        }
        Resume resume = found.get();
        ResumeRevision current = resume.getCurrentRevision();
        if (address.number().isEmpty() && current.getHtml().equals(ready.html())) {
            return new ResumeSaveResult.Unchanged();
        }
        Optional<ResumeRevision> base = address.number().isPresent()
                ? resumeRevisionRepository.findByResumeIdAndNumber(
                        resume.getId(), address.number().getAsInt())
                : Optional.of(current);
        if (base.isEmpty()) {
            return new ResumeSaveResult.UnknownRevision();
        }
        int number = resumeRevisionRepository.findLastNumber(resume.getId()) + 1;
        ResumeRevision written = new ResumeRevision(resume, number, base.get(), author, ready.html(), ready.template());
        entityManager.persist(written);
        resume.takeAsCurrent(written, ready.title(), clock.instant());
        changes.publishEvent(new ResumeChanged(ownerId));
        return new ResumeSaveResult.Saved(
                address.slug(), number, base.get().getNumber(), base.get().getNumber() == current.getNumber());
    }

    private ResumeCreateResult createResume(
            UUID ownerId, String slug, CheckedResumeDocument.Ready ready, RevisionAuthor author) {
        if (resumeRepository.existsByOwnerIdAndSlug(ownerId, slug)) {
            return new ResumeCreateResult.AlreadyExists();
        }
        Instant now = clock.instant();
        Resume resume = new Resume(userRepository.getReferenceById(ownerId), slug, ready.title(), now);
        ResumeRevision first = new ResumeRevision(resume, 1, null, author, ready.html(), ready.template());
        // The CV row is written first and points at a revision that is not there yet, which the foreign key
        // allows until the transaction commits (ADR-0025).
        resume.takeAsCurrent(first, ready.title(), now);
        entityManager.persist(resume);
        entityManager.persist(first);
        changes.publishEvent(new ResumeChanged(ownerId));
        return new ResumeCreateResult.Created();
    }

    private CheckedResumeDocument checkIncomingDocument(String slug, String html) {
        if (!ResumeAddress.isSlug(slug)) {
            return new ResumeRejection.InvalidSlug();
        }
        int bytes = html.getBytes(StandardCharsets.UTF_8).length;
        if (bytes > MAX_DOCUMENT_BYTES) {
            return new ResumeRejection.TooLarge(bytes, MAX_DOCUMENT_BYTES);
        }
        return switch (validator.validate(html)) {
            case ResumeDocumentValidation.Invalid invalid -> new ResumeRejection.InvalidDocument(invalid.problems());
            // The boundary requires resume:title, so the fallback to the slug never shows in practice.
            case ResumeDocumentValidation.Valid valid ->
                new CheckedResumeDocument.Ready(
                        valid.html(),
                        valid.template(),
                        MetaTags.read(valid.html(), "resume:title").orElse(slug));
        };
    }

    private Optional<ResumeRevision> storedRevision(UUID ownerId, ResumeAddress address) {
        OptionalInt number = address.number();
        if (number.isPresent()) {
            return resumeRevisionRepository.findByAddress(ownerId, address.slug(), number.getAsInt());
        }
        return resumeRepository
                .findByOwnerIdAndSlugAndDeletedAtIsNull(ownerId, address.slug())
                .map(Resume::getCurrentRevision);
    }

    /**
     * Storage holds the visual version, which is answered as it is. The ATS version is the same document restyled
     * for this request (ADR-0005) and is never stored.
     */
    private ResumeDocumentResult document(ResumeRevision stored, TemplateVariant variant) {
        int number = stored.getNumber();
        int current = stored.getResume().getCurrentRevision().getNumber();
        if (variant == TemplateVariant.VISUAL) {
            return new ResumeDocumentResult.Found(stored.getHtml(), number, current);
        }
        return switch (templateStyles.styled(stored.getHtml(), variant)) {
            case TemplateStylesResult.Styled styled -> new ResumeDocumentResult.Found(styled.html(), number, current);
            case TemplateStylesResult.Problem problem -> new ResumeDocumentResult.NoVariant(problem.problem());
        };
    }
}
