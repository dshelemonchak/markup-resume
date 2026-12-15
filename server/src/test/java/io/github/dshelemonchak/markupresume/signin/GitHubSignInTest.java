package io.github.dshelemonchak.markupresume.signin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class GitHubSignInTest {

    @Test
    void refusesToStartOnHttpsWithoutAnAllowlist() {
        assertThatThrownBy(() -> new GitHubSignIn(null, null, null, " , ", "https://markup.example"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ALLOWED_GITHUB_IDS");
    }

    @Test
    void letsAnyoneInOnALocalRun() {
        assertThatCode(() -> new GitHubSignIn(null, null, null, "", "http://localhost:4200"))
                .doesNotThrowAnyException();
    }

    @Test
    void letsAnyoneInOnHttpsWhenTheAllowlistIsAStar() {
        GitHubSignIn signIn = new GitHubSignIn(null, null, null, "*", "https://markup.example");

        assertThat(signIn.mayJoin("424242")).isTrue();
    }

    @Test
    void letsInOnlyTheListedIds() {
        GitHubSignIn signIn = new GitHubSignIn(null, null, null, "1001, 1002", "https://markup.example");

        assertThat(signIn.mayJoin("1001")).isTrue();
        assertThat(signIn.mayJoin("9999")).isFalse();
    }
}
