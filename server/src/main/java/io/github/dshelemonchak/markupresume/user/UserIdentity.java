package io.github.dshelemonchak.markupresume.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;

/** The account a user signs in with at an identity provider; one user per account. */
@Entity
@Table(name = "user_identities")
class UserIdentity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    /** The Postgres enum identity_provider, whose labels are the providers' names. */
    @ColumnTransformer(write = "?::identity_provider")
    private String provider;

    @Column(name = "provider_user_id")
    private String providerUserId;

    private String email;

    protected UserIdentity() {}

    UserIdentity(UUID id, User user, String provider, String providerUserId, String email) {
        this.id = id;
        this.user = user;
        this.provider = provider;
        this.providerUserId = providerUserId;
        this.email = email;
    }
}
