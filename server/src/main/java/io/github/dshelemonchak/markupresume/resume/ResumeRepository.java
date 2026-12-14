package io.github.dshelemonchak.markupresume.resume;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** The CVs of ADR-0025. A CV in the trash (deleted_at) is gone as far as the API is concerned. */
public interface ResumeRepository extends JpaRepository<Resume, UUID> {

    /** The current revision comes with the CV: the list shows its number, and a document is read from it. */
    @EntityGraph(attributePaths = {"currentRevision", "tags"})
    List<Resume> findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(UUID ownerId);

    @EntityGraph(attributePaths = "currentRevision")
    Optional<Resume> findByOwnerIdAndSlugAndDeletedAtIsNull(UUID ownerId, String slug);

    /** The CV locked until the transaction ends, so writes to one CV take turns and each sees the latest revision. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select resume from Resume resume
            where resume.owner.id = :ownerId and resume.slug = :slug and resume.deletedAt is null
            """)
    Optional<Resume> findAndLockByOwnerIdAndSlug(@Param("ownerId") UUID ownerId, @Param("slug") String slug);

    /** A slug is taken for good: the unique constraint counts the CVs in the trash too. */
    boolean existsByOwnerIdAndSlug(UUID ownerId, String slug);
}
