package io.github.dshelemonchak.markupresume;

import io.github.dshelemonchak.markupresume.adapters.api.http.Readiness;
import io.github.dshelemonchak.markupresume.adapters.storage.postgres.DatabaseReachability;
import io.github.dshelemonchak.markupresume.app.signin.ResolveSession;
import io.github.dshelemonchak.markupresume.domain.session.SessionRepository;
import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.context.annotation.Bean;

/** The composition root, like main.ts: the only place where adapters meet. */
// Without the exclusion Spring Boot adds a user with a generated password, which it also writes to the log.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class MarkupResumeApplication {

    public static void main(String[] args) {
        SpringApplication.run(MarkupResumeApplication.class, args);
    }

    @Bean
    Readiness readiness(DatabaseReachability database) {
        return database::isReachable;
    }

    @Bean
    ResolveSession resolveSession(SessionRepository sessions) {
        return new ResolveSession(sessions, Clock.systemUTC());
    }
}
