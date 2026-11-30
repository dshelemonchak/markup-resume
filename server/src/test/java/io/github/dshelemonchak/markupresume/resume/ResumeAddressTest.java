package io.github.dshelemonchak.markupresume.resume;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The same addresses as parseResumeAddress in packages/app. */
class ResumeAddressTest {

    @Test
    void readsACvWithoutARevision() {
        assertThat(ResumeAddress.parse("senior-angular"))
                .contains(new ResumeAddress("senior-angular", OptionalInt.empty()));
    }

    @Test
    void readsTheRevisionAfterTheAt() {
        assertThat(ResumeAddress.parse("senior-angular@13"))
                .contains(new ResumeAddress("senior-angular", OptionalInt.of(13)));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Senior-Angular",
                "senior_angular",
                "senior--angular",
                "-senior",
                "senior-",
                "../etc/passwd",
                "/senior",
                "senior angular",
                "",
                "senior-angular@",
                "senior-angular@0",
                "senior-angular@01",
                "senior-angular@-1",
                "senior-angular@13@2",
                // A number no revision could have: the address is not one, rather than a CV that is missing.
                "senior-angular@1234567890"
            })
    void rejectsAnythingElse(String address) {
        assertThat(ResumeAddress.parse(address)).isEmpty();
    }

    @Test
    void rejectsASlugOverAHundredCharacters() {
        assertThat(ResumeAddress.parse("a".repeat(100))).isPresent();
        assertThat(ResumeAddress.parse("a".repeat(101))).isEmpty();
    }
}
