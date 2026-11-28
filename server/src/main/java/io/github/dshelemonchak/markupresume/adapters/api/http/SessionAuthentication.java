package io.github.dshelemonchak.markupresume.adapters.api.http;

import io.github.dshelemonchak.markupresume.domain.session.Session;
import io.github.dshelemonchak.markupresume.domain.user.User;
import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;

/** A request that carried a live session cookie: the session is the whole authentication, there are no roles. */
final class SessionAuthentication extends AbstractAuthenticationToken {

    private final Session session;

    SessionAuthentication(Session session) {
        super(List.of());
        this.session = session;
        setAuthenticated(true);
    }

    Session session() {
        return session;
    }

    @Override
    public User getPrincipal() {
        return session.user();
    }

    @Override
    public Object getCredentials() {
        return null;
    }
}
