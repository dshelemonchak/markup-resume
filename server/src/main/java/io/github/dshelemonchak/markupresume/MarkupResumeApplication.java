package io.github.dshelemonchak.markupresume;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

/** The Java server of Markup Résumé: the routes it has taken over from the Node app (server/README.md). */
// Without the exclusion Spring Boot adds a user with a generated password, which it also writes to the log.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
// The event streams send a heartbeat on a timer (LiveEvents).
@EnableScheduling
public class MarkupResumeApplication {

    public static void main(String[] args) {
        SpringApplication.run(MarkupResumeApplication.class, args);
    }

    /** The clock the services read, so a test can hold the time still. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
