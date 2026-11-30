package io.github.dshelemonchak.markupresume.resume;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** The CVs of ADR-0025. A CV in the trash (deleted_at) is gone as far as the API is concerned. */
public interface ResumeRepository extends JpaRepository<Resume, UUID> {

    /** The current revision comes with the CV: the list shows its number, and a document is read from it. */
    @EntityGraph(attributePaths = "currentRevision")
    List<Resume> findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(UUID ownerId);

    @EntityGraph(attributePaths = "currentRevision")
    Optional<Resume> findByOwnerIdAndSlugAndDeletedAtIsNull(UUID ownerId, String slug);
}
