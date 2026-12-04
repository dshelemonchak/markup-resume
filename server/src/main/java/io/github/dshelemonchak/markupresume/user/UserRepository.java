package io.github.dshelemonchak.markupresume.user;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** The users the Node app's GitHub sign-in writes. A new CV needs its owner, and nothing more so far. */
public interface UserRepository extends JpaRepository<User, UUID> {}
