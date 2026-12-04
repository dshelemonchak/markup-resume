package io.github.dshelemonchak.markupresume.resume;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Revisions by the address they are asked for: slug@number, within one owner's CVs. */
public interface ResumeRevisionRepository extends JpaRepository<ResumeRevision, UUID> {

    /** The CV comes with the revision, because the answer says which revision of it is the current one. */
    @Query("""
            select revision from ResumeRevision revision
            join fetch revision.resume resume
            join fetch resume.currentRevision
            where resume.owner.id = :ownerId
              and resume.slug = :slug
              and resume.deletedAt is null
              and revision.number = :number
            """)
    Optional<ResumeRevision> findByAddress(
            @Param("ownerId") UUID ownerId, @Param("slug") String slug, @Param("number") int number);

    Optional<ResumeRevision> findByResumeIdAndNumber(UUID resumeId, int number);

    @Query("select max(revision.number) from ResumeRevision revision where revision.resume.id = :resumeId")
    int findLastNumber(@Param("resumeId") UUID resumeId);
}
