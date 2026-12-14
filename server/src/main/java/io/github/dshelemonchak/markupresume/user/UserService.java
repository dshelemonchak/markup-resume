package io.github.dshelemonchak.markupresume.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** The users behind the accounts people sign in with. */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final UserIdentityRepository userIdentityRepository;
    private final TransactionTemplate transactions;
    private final long maxUsers;

    UserService(
            UserRepository userRepository,
            UserIdentityRepository userIdentityRepository,
            TransactionTemplate transactions,
            @Value("${markup.max-users}") long maxUsers) {
        this.userRepository = userRepository;
        this.userIdentityRepository = userIdentityRepository;
        this.transactions = transactions;
        this.maxUsers = maxUsers;
    }

    /**
     * The user who signs in with this GitHub account, created with it on its first sign-in; empty when that would
     * pass the user limit, and then nothing is stored. When two first sign-ins of one account race, the unique
     * constraint stops the second, and it finds the user the first one created.
     */
    public Optional<User> findOrCreate(GitHubAccount account) {
        return userIdentityRepository.findUserByGitHubId(account.id()).or(() -> signUp(account));
    }

    private Optional<User> signUp(GitHubAccount account) {
        if (userRepository.count() >= maxUsers) {
            return Optional.empty();
        }
        try {
            return Optional.of(transactions.execute(status -> create(account)));
        } catch (DataIntegrityViolationException taken) {
            // The transaction rolled back, so the user row of this attempt is gone too.
            return Optional.of(
                    userIdentityRepository.findUserByGitHubId(account.id()).orElseThrow(() -> taken));
        }
    }

    /** The user who signs in with this GitHub account, if they have signed in at least once. */
    public Optional<CurrentUser> findByGitHubId(String gitHubId) {
        return userIdentityRepository.findUserByGitHubId(gitHubId).map(CurrentUser::of);
    }

    public Optional<CurrentUser> findById(UUID id) {
        return userRepository.findById(id).map(CurrentUser::of);
    }

    private User create(GitHubAccount account) {
        User user = userRepository.save(new User(UUID.randomUUID(), account.name(), account.email()));
        userIdentityRepository.saveAndFlush(
                new UserIdentity(UUID.randomUUID(), user, "github", account.id(), account.email()));
        return user;
    }
}
