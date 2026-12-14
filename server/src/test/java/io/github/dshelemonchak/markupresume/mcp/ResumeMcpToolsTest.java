package io.github.dshelemonchak.markupresume.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.resume.Tag;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class ResumeMcpToolsTest {

    @Test
    void setResumeTagsDescriptionNamesEveryAllowedTag() {
        assertThat(ResumeMcpTools.SET_RESUME_TAGS_DESCRIPTION)
                .contains(Stream.of(Tag.values()).map(Tag::label).toList());
    }
}
