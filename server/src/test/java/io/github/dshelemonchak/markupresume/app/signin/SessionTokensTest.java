package io.github.dshelemonchak.markupresume.app.signin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SessionTokensTest {

    /** The SHA-256 of 32 zero bytes, which is what 43 'A's decode to. */
    private static final String HASH_OF_ZEROS = "66687aadf862bd776c8fc18b8e9f8e20089714856ee233b3902a591d0d5f2925";

    @Test
    void hashesATokenWithSha256() {
        assertThat(SessionTokens.hash("A".repeat(43)).map(HexFormat.of()::formatHex))
                .contains(HASH_OF_ZEROS);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not-a-token", "AAAA+AAA/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", "A=", "A", "A A"})
    void hashesNothingThatIsNotAToken(String value) {
        assertThat(SessionTokens.hash(value)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {42, 44})
    void takesOnly32BytesWorthOfToken(int length) {
        assertThat(SessionTokens.hash("A".repeat(length))).isEmpty();
    }
}
