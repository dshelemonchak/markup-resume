package io.github.dshelemonchak.markupresume.user;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** The users that signing in with GitHub creates, here or in the Node app. */
public interface UserRepository extends JpaRepository<User, UUID> {}
