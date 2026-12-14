package io.github.dshelemonchak.markupresume.template;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MetaTagsTest {

    @Test
    void readsMetaOnlyFromTheHead() {
        String html = "<!doctype html><html><head></head>"
                + "<body><meta name=\"resume:title\" content=\"From the body\"></body></html>";

        assertThat(MetaTags.read(html, "resume:title")).isEmpty();
    }
}
