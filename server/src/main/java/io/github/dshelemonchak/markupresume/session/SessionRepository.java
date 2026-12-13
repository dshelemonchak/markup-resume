package io.github.dshelemonchak.markupresume.session;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** The sessions that signing in starts, here or in the Node app. */
public interface SessionRepository extends JpaRepository<Session, UUID> {

    /**
     * The live session with this token hash: not expired, and seen since the idle cutoff. The user comes with it,
     * because the caller needs the name and the session is read outside any later transaction.
     */
    @Query("""
            select session from Session session
            join fetch session.user
            where session.tokenHash = :tokenHash
              and session.expiresAt > :now
              and session.lastSeenAt >= :idleSince
            """)
    Optional<Session> findActive(
            @Param("tokenHash") byte[] tokenHash, @Param("now") Instant now, @Param("idleSince") Instant idleSince);

    void deleteByTokenHash(byte[] tokenHash);

    /** Deletes the sessions that expired, or went idle, before these times; returns how many. */
    @Modifying
    @Query("""
            delete from Session session
            where session.expiresAt < :expiredBefore
               or session.lastSeenAt < :idleBefore
            """)
    int deleteEnded(@Param("expiredBefore") Instant expiredBefore, @Param("idleBefore") Instant idleBefore);
}
