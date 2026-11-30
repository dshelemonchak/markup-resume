package io.github.dshelemonchak.markupresume.session;

import io.github.dshelemonchak.markupresume.user.CurrentUser;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;

/** A request that carried a live session cookie: the user is the whole authentication, there are no roles. */
public final class SessionAuthentication extends AbstractAuthenticationToken {

    private final CurrentUser user;

    public SessionAuthentication(CurrentUser user) {
        super(List.of());
        this.user = user;
        setAuthenticated(true);
    }

    @Override
    public CurrentUser getPrincipal() {
        return user;
    }

    @Override
    public Object getCredentials() {
        return null;
    }
}
