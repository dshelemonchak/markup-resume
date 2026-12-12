package io.github.dshelemonchak.markupresume.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** The users behind the accounts people sign in with. */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final UserIdentityRepository userIdentityRepository;
    private final TransactionTemplate transactions;

    UserService(
            UserRepository userRepository,
            UserIdentityRepository userIdentityRepository,
            TransactionTemplate transactions) {
        this.userRepository = userRepository;
        this.userIdentityRepository = userIdentityRepository;
        this.transactions = transactions;
    }

    /**
     * The user who signs in with this GitHub account, created with it on its first sign-in. When two first sign-ins
     * race, the unique constraint on the account stops the second, and it finds the user the first one created.
     */
    public User findOrCreate(GitHubAccount account) {
        return userIdentityRepository.findUserByGitHubId(account.id()).orElseGet(() -> {
            try {
                return transactions.execute(status -> create(account));
            } catch (DataIntegrityViolationException taken) {
                // The transaction rolled back, so the user row of this attempt is gone too.
                return userIdentityRepository.findUserByGitHubId(account.id()).orElseThrow(() -> taken);
            }
        });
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
