package io.github.dshelemonchak.markupresume.application;

import io.github.dshelemonchak.markupresume.user.User;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ApplicationRepository extends JpaRepository<Application, UUID> {

    @Query("""
            select new io.github.dshelemonchak.markupresume.application.ApplicationRow(
                application.id, application.companyName, application.position, application.vacancyUrl,
                application.status, resume.slug, revision.number,
                case when resume.deletedAt is not null then true else false end, application.hasLetter, application.appliedAt,
                application.updatedAt, application.stack, application.salaryText, application.employmentNote,
                application.nextStep, application.notes)
            from Application application
                left join io.github.dshelemonchak.markupresume.resume.Resume resume
                    on resume.id = application.resumeId
                left join io.github.dshelemonchak.markupresume.resume.ResumeRevision revision
                    on revision.id = application.sentRevisionId
            where application.ownerId = :ownerId and application.deletedAt is null
            order by application.appliedAt desc nulls last, application.createdAt desc
            """)
    List<ApplicationRow> listRowsByOwnerId(@Param("ownerId") UUID ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select owner from User owner where owner.id = :ownerId")
    Optional<User> findAndLockOwner(@Param("ownerId") UUID ownerId);
}
