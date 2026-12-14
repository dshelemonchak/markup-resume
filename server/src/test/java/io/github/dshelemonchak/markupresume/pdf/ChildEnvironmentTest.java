package io.github.dshelemonchak.markupresume.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ChildEnvironmentTest {

    @Test
    void keepsOnlyPathLangAndHome() {
        ProcessBuilder builder = new ProcessBuilder("true");
        builder.environment().put("SPRING_DATASOURCE_PASSWORD", "secret");

        ChildEnvironment.restrict(builder, Path.of("/tmp/home"));

        assertThat(builder.environment()).containsOnlyKeys("PATH", "LANG", "HOME");
        assertThat(builder.environment().get("HOME")).isEqualTo("/tmp/home");
    }
}
