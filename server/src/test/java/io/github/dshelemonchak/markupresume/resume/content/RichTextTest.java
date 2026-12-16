package io.github.dshelemonchak.markupresume.resume.content;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.dshelemonchak.markupresume.resume.content.RichText.Fragment;
import org.junit.jupiter.api.Test;

class RichTextTest {

    @Test
    void returnsOnePlainFragmentWhenThereIsNoBold() {
        assertThat(RichText.fragments("plain text")).containsExactly(new Fragment("plain text", false));
    }

    @Test
    void returnsOneBoldFragmentForOneBoldRun() {
        assertThat(RichText.fragments("hello **world**"))
                .containsExactly(new Fragment("hello ", false), new Fragment("world", true));
    }

    @Test
    void returnsFragmentsInOrderForMultipleBoldRuns() {
        assertThat(RichText.fragments("**a** and **b**"))
                .containsExactly(new Fragment("a", true), new Fragment(" and ", false), new Fragment("b", true));
    }

    @Test
    void keepsAnUnterminatedMarkerAsPlainText() {
        assertThat(RichText.fragments("hello **world")).containsExactly(new Fragment("hello **world", false));
    }

    @Test
    void returnsNoFragmentsForAnEmptyString() {
        assertThat(RichText.fragments("")).isEmpty();
    }

    @Test
    void returnsNoFragmentsForNull() {
        assertThat(RichText.fragments(null)).isEmpty();
    }

    @Test
    void keepsAnEmptyBoldPairAsPlainTextSinceItWrapsNoText() {
        assertThat(RichText.fragments("a ****b")).containsExactly(new Fragment("a ****b", false));
    }
}
