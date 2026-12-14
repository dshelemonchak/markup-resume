package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.user.User;
import jakarta.persistence.LockModeType;
import java.util.Collection;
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

    /** Only the columns the list shows: the revision's html is never read for a list. */
    @Query("""
            select new io.github.dshelemonchak.markupresume.resume.ResumeListRow(
                resume.id, resume.slug, resume.title, revision.number, resume.updatedAt, resume.pinnedAt)
            from Resume resume join resume.currentRevision revision
            where resume.owner.id = :ownerId and resume.deletedAt is null
            order by resume.updatedAt desc
            """)
    List<ResumeListRow> listRowsByOwnerId(@Param("ownerId") UUID ownerId);

    @Query("""
            select new io.github.dshelemonchak.markupresume.resume.ResumeTagRow(resume.id, tag)
            from Resume resume join resume.tags tag
            where resume.owner.id = :ownerId and resume.deletedAt is null
            """)
    List<ResumeTagRow> listTagRowsByOwnerId(@Param("ownerId") UUID ownerId);

    @Query("""
            select new io.github.dshelemonchak.markupresume.resume.ResumeRevisionNumberRow(resume.id, revision.number)
            from Resume resume join resume.currentRevision revision
            where resume.id in :ids
            """)
    List<ResumeRevisionNumberRow> findCurrentRevisionNumbersByIds(@Param("ids") Collection<UUID> ids);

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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select owner from User owner where owner.id = :ownerId")
    Optional<User> findAndLockOwner(@Param("ownerId") UUID ownerId);

    long countByOwnerId(UUID ownerId);

    @Query("""
            select coalesce(sum(octet_length(revision.html)), 0) from ResumeRevision revision
            where revision.resume.owner.id = :ownerId
            """)
    long sumDocumentBytesByOwnerId(@Param("ownerId") UUID ownerId);
}
