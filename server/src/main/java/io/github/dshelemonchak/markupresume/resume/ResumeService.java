package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.template.TemplateStyles;
import io.github.dshelemonchak.markupresume.template.TemplateStylesResult;
import io.github.dshelemonchak.markupresume.template.TemplateVariant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What the API does with one owner's CVs: lists them, and reads a document in the version asked for. */
@Service
@Transactional(readOnly = true)
public class ResumeService {

    private final ResumeRepository resumes;
    private final ResumeRevisionRepository revisions;
    private final TemplateStyles templateStyles;

    ResumeService(ResumeRepository resumes, ResumeRevisionRepository revisions, TemplateStyles templateStyles) {
        this.resumes = resumes;
        this.revisions = revisions;
        this.templateStyles = templateStyles;
    }

    /** The owner's CVs, most recently changed first. */
    public List<ResumeSummary> list(UUID ownerId) {
        return resumes.findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(ownerId).stream()
                .map(ResumeSummary::of)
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
        Optional<String> html = storedDocument(ownerId, parsed.get());
        if (html.isEmpty()) {
            return new ResumeDocumentResult.NotFound();
        }
        return document(html.get(), variant);
    }

    private Optional<String> storedDocument(UUID ownerId, ResumeAddress address) {
        OptionalInt number = address.number();
        if (number.isPresent()) {
            return revisions
                    .findByAddress(ownerId, address.slug(), number.getAsInt())
                    .map(ResumeRevision::getHtml);
        }
        return resumes.findByOwnerIdAndSlugAndDeletedAtIsNull(ownerId, address.slug())
                .map(Resume::getCurrentRevision)
                .map(ResumeRevision::getHtml);
    }

    /**
     * Storage holds the visual version, which is answered as it is. The ATS version is the same document restyled
     * for this request (ADR-0005) and is never stored.
     */
    private ResumeDocumentResult document(String stored, TemplateVariant variant) {
        if (variant == TemplateVariant.VISUAL) {
            return new ResumeDocumentResult.Found(stored);
        }
        return switch (templateStyles.styled(stored, variant)) {
            case TemplateStylesResult.Styled styled -> new ResumeDocumentResult.Found(styled.html());
            case TemplateStylesResult.Problem problem -> new ResumeDocumentResult.NoVariant(problem.problem());
        };
    }
}
