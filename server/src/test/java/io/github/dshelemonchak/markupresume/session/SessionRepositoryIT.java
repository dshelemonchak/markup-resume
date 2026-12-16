package io.github.dshelemonchak.markupresume.session;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.resume.ResumeDocumentValidator;
import io.github.dshelemonchak.markupresume.resume.migration.HtmlRevisionsToJsonMigration;
import io.github.dshelemonchak.markupresume.template.TemplateLibrary;
import io.github.dshelemonchak.markupresume.user.User;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The sessions the Node app writes, read back from Postgres on the schema of V1. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import({HtmlRevisionsToJsonMigration.class, ResumeDocumentValidator.class, TemplateLibrary.class})
class SessionRepositoryIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:18-alpine").withInitScript("db/migration/V1__node_schema.sql");

    private static final Instant NOW = Instant.parse("2026-11-02T10:00:00Z");
    private static final Instant IDLE_SINCE = NOW.minus(Duration.ofDays(7));

    @Autowired
    SessionRepository sessionRepository;

    @Autowired
    TestEntityManager entityManager;

    private User alex;

    @BeforeEach
    void signInAUser() {
        alex = entityManager.persistAndFlush(new User(UUID.randomUUID(), "Alex"));
    }

    @Test
    void findsAnActiveSessionWithItsUser() {
        Session session = store(hash((byte) 1), NOW, NOW.plus(Duration.ofDays(30)));

        Optional<Session> found = sessionRepository.findActive(hash((byte) 1), NOW, IDLE_SINCE);

        assertThat(found).map(Session::getId).contains(session.getId());
        assertThat(found).map(Session::getUser).map(User::getName).contains("Alex");
    }

    @Test
    void findsNoSessionForAnUnknownTokenHash() {
        store(hash((byte) 1), NOW, NOW.plus(Duration.ofDays(30)));

        assertThat(sessionRepository.findActive(hash((byte) 2), NOW, IDLE_SINCE))
                .isEmpty();
    }

    @Test
    void findsNoSessionThatHasExpired() {
        store(hash((byte) 1), NOW, NOW);

        assertThat(sessionRepository.findActive(hash((byte) 1), NOW, IDLE_SINCE))
                .isEmpty();
    }

    @Test
    void findsNoSessionLastSeenBeforeTheIdleCutoff() {
        store(hash((byte) 1), IDLE_SINCE.minusMillis(1), NOW.plus(Duration.ofDays(30)));

        assertThat(sessionRepository.findActive(hash((byte) 1), NOW, IDLE_SINCE))
                .isEmpty();
    }

    @Test
    void writesActivityRecordedOnAManagedSession() {
        Session session = store(hash((byte) 1), NOW.minus(Duration.ofDays(1)), NOW.plus(Duration.ofDays(30)));

        session.touch(NOW);
        entityManager.flush();
        entityManager.clear();

        assertThat(sessionRepository.findActive(hash((byte) 1), NOW, IDLE_SINCE))
                .map(Session::getLastSeenAt)
                .contains(NOW);
    }

    @Test
    void deletesOnlySessionsThatExpiredOrWentIdleBeforeTheGivenTimes() {
        Instant cutoff = NOW.minus(Duration.ofDays(7));
        store(hash((byte) 1), NOW, cutoff.minusMillis(1));
        store(hash((byte) 2), cutoff.minusMillis(1), NOW.plus(Duration.ofDays(30)));
        Session live = store(hash((byte) 3), NOW, NOW.plus(Duration.ofDays(30)));
        Session endedLately = store(hash((byte) 4), NOW, cutoff.plusMillis(1));

        assertThat(sessionRepository.deleteEnded(cutoff, cutoff)).isEqualTo(2);
        entityManager.clear();

        assertThat(sessionRepository.findAll())
                .extracting(Session::getId)
                .containsExactlyInAnyOrder(live.getId(), endedLately.getId());
    }

    private Session store(byte[] tokenHash, Instant lastSeenAt, Instant expiresAt) {
        return entityManager.persistAndFlush(new Session(UUID.randomUUID(), tokenHash, lastSeenAt, expiresAt, alex));
    }

    private static byte[] hash(byte fill) {
        byte[] bytes = new byte[32];
        Arrays.fill(bytes, fill);
        return bytes;
    }
}
