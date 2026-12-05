package io.github.dshelemonchak.markupresume.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface UserIdentityRepository extends JpaRepository<UserIdentity, UUID> {

    /** The provider is a literal: Postgres compares its enum column with a literal, not with a varchar parameter. */
    @Query("""
            select identity.user from UserIdentity identity
            where identity.provider = 'github' and identity.providerUserId = :gitHubId
            """)
    Optional<User> findUserByGitHubId(@Param("gitHubId") String gitHubId);
}
