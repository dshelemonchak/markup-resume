package io.github.dshelemonchak.markupresume.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** The users behind the accounts people sign in with. */
@Service
public class UserService {

    private final UserRepository users;
    private final UserIdentityRepository identities;
    private final TransactionTemplate transactions;

    UserService(UserRepository users, UserIdentityRepository identities, TransactionTemplate transactions) {
        this.users = users;
        this.identities = identities;
        this.transactions = transactions;
    }

    /**
     * The user who signs in with this GitHub account, created with it on its first sign-in. When two first sign-ins
     * race, the unique constraint on the account stops the second, and it finds the user the first one created.
     */
    public User findOrCreate(GitHubAccount account) {
        return identities.findUserByGitHubId(account.id()).orElseGet(() -> {
            try {
                return transactions.execute(status -> create(account));
            } catch (DataIntegrityViolationException taken) {
                // The transaction rolled back, so the user row of this attempt is gone too.
                return identities.findUserByGitHubId(account.id()).orElseThrow(() -> taken);
            }
        });
    }

    /** The user who signs in with this GitHub account, if they have signed in at least once. */
    public Optional<CurrentUser> findByGitHubId(String gitHubId) {
        return identities.findUserByGitHubId(gitHubId).map(CurrentUser::of);
    }

    private User create(GitHubAccount account) {
        User user = users.save(new User(UUID.randomUUID(), account.name(), account.email()));
        identities.saveAndFlush(new UserIdentity(UUID.randomUUID(), user, "github", account.id(), account.email()));
        return user;
    }
}
