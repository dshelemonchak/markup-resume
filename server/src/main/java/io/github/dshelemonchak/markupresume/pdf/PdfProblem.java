package io.github.dshelemonchak.markupresume.pdf;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.List;

/**
 * What the PDF check found, as a code with its details: the UI phrases it in the user's language, so the server
 * holds no wording. On the wire the code comes first, as in the Node app: {@code {"code":"font-type3","font":"…"}}.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "code")
public sealed interface PdfProblem {

    /** A font drawn as shapes: its text cannot be copied or searched. */
    @JsonTypeName("font-type3")
    record FontType3(String font) implements PdfProblem {}

    /** A font that is not embedded: the PDF looks different on other machines. */
    @JsonTypeName("font-not-embedded")
    record FontNotEmbedded(String font) implements PdfProblem {}

    /** A font without a Unicode map: its text copies as garbage. */
    @JsonTypeName("font-no-unicode")
    record FontNoUnicode(String font) implements PdfProblem {}

    /** Words of the page the PDF text does not have, once per missing occurrence. */
    @JsonTypeName("words-missing")
    record WordsMissing(List<String> words) implements PdfProblem {}

    /** Words in the PDF text the page does not have, once per extra occurrence. */
    @JsonTypeName("words-extra")
    record WordsExtra(List<String> words) implements PdfProblem {}

    /** A block that comes earlier in the PDF text than on the page: the reading order is off. */
    @JsonTypeName("block-out-of-order")
    record BlockOutOfOrder(String block) implements PdfProblem {}

    /** A block that does not come out of the PDF in one piece: other text cuts into it. */
    @JsonTypeName("block-split")
    record BlockSplit(String block) implements PdfProblem {}

    /** A link of the page that cannot be clicked in the PDF. */
    @JsonTypeName("link-not-clickable")
    record LinkNotClickable(String text, String href) implements PdfProblem {}
}
