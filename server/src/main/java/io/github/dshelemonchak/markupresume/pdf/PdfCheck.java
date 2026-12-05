package io.github.dshelemonchak.markupresume.pdf;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Compares a PDF with the page it was printed from, for what goes wrong when its text is copied or parsed
 * (ADR-0009): fonts that give no text back, words split or merged by letter spacing, text that is lost or added,
 * blocks that come apart or out of order (columns read across), and links that do not click. An empty list means
 * the PDF reads like the page. The same check as {@code domain/pdf/pdf-check.ts} in packages/app.
 */
public final class PdfCheck {

    /** JavaScript's {@code \s}, which the Node check and the page snapshot split on; Java's {@code \s} is ASCII. */
    static final Pattern WHITESPACE = Pattern.compile(
            "[\\t\\n\\x0B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]+");

    private static final Pattern TYPE_3 = Pattern.compile("type ?3", Pattern.CASE_INSENSITIVE);
    private static final Pattern DASHES = Pattern.compile("[\\u2010-\\u2015\\u2212]");
    private static final Pattern SINGLE_QUOTES = Pattern.compile("[\\u2018\\u2019\\u201B]");
    private static final Pattern DOUBLE_QUOTES = Pattern.compile("[\\u201C\\u201D\\u201F]");
    private static final Pattern SPACES = Pattern.compile("[\\u00A0\\u202F\\u2009]");
    private static final Pattern INVISIBLE = Pattern.compile("[\\u00AD\\u200B]");

    private PdfCheck() {}

    public static List<PdfProblem> check(PageSnapshot page, PdfFacts pdf) {
        List<PdfProblem> problems = new ArrayList<>();
        problems.addAll(checkFonts(pdf.fonts()));
        problems.addAll(checkWords(page, pdf));
        problems.addAll(checkBlocks(page, pdf));
        problems.addAll(checkLinks(page, pdf));
        return problems;
    }

    private static List<PdfProblem> checkFonts(List<PdfFacts.Font> fonts) {
        List<PdfProblem> problems = new ArrayList<>();
        for (PdfFacts.Font font : fonts) {
            if (TYPE_3.matcher(font.type()).find()) {
                problems.add(new PdfProblem.FontType3(font.name()));
                continue;
            }
            if (!font.embedded()) {
                problems.add(new PdfProblem.FontNotEmbedded(font.name()));
            }
            if (!font.unicode()) {
                problems.add(new PdfProblem.FontNoUnicode(font.name()));
            }
        }
        return problems;
    }

    /** Every word of the page is in the PDF text exactly as often, and nothing else is. */
    private static List<PdfProblem> checkWords(PageSnapshot page, PdfFacts pdf) {
        Map<String, Integer> expected = count(
                page.blocks().stream().flatMap(block -> words(block).stream()).toList());
        Map<String, Integer> found = count(pdfWords(pdf.text(), expected));
        List<String> missing = difference(expected, found);
        List<String> extra = difference(found, expected);
        List<PdfProblem> problems = new ArrayList<>();
        if (!missing.isEmpty()) {
            problems.add(new PdfProblem.WordsMissing(missing));
        }
        if (!extra.isEmpty()) {
            problems.add(new PdfProblem.WordsExtra(extra));
        }
        return problems;
    }

    /**
     * Each block comes out of the PDF in one piece, and the blocks come in page order: a two-column layout must not
     * be read across the columns. Compared without whitespace, so line breaks inside a block do not matter.
     */
    private static List<PdfProblem> checkBlocks(PageSnapshot page, PdfFacts pdf) {
        String text = squeeze(pdf.text());
        List<PdfProblem> problems = new ArrayList<>();
        int cursor = 0;
        for (String block : page.blocks()) {
            String wanted = squeeze(block);
            int at = text.indexOf(wanted, cursor);
            if (at != -1) {
                cursor = at + wanted.length();
            } else if (text.contains(wanted)) {
                problems.add(new PdfProblem.BlockOutOfOrder(block));
            } else {
                problems.add(new PdfProblem.BlockSplit(block));
            }
        }
        return problems;
    }

    private static List<PdfProblem> checkLinks(PageSnapshot page, PdfFacts pdf) {
        Set<String> clickable = new HashSet<>(pdf.links());
        return page.links().stream()
                .filter(link -> !clickable.contains(link.href()))
                .<PdfProblem>map(link -> new PdfProblem.LinkNotClickable(link.text(), link.href()))
                .toList();
    }

    /** Typography a PDF may write differently from the page, mapped to one form. */
    private static String normalize(String text) {
        String result = Normalizer.normalize(text, Normalizer.Form.NFKC);
        result = DASHES.matcher(result).replaceAll("-");
        result = SINGLE_QUOTES.matcher(result).replaceAll("'");
        result = DOUBLE_QUOTES.matcher(result).replaceAll("\"");
        result = SPACES.matcher(result).replaceAll(" ");
        return INVISIBLE.matcher(result).replaceAll("");
    }

    private static List<String> words(String text) {
        return split(normalize(text));
    }

    /** Whitespace-separated words, without the empty strings a split leaves at the edges. */
    private static List<String> split(String text) {
        return Arrays.stream(WHITESPACE.split(text))
                .filter(word -> !word.isEmpty())
                .toList();
    }

    /**
     * The words of the PDF text. A word broken after its hyphen at the end of a line ("end-" / "to-end") is joined
     * back when the page has the whole word.
     */
    private static List<String> pdfWords(String text, Map<String, Integer> pageWords) {
        List<String> result = new ArrayList<>();
        for (String line : normalize(text).split("\n", -1)) {
            List<String> lineWords = new ArrayList<>(split(line));
            if (!result.isEmpty() && !lineWords.isEmpty()) {
                String previous = result.getLast();
                if (previous.endsWith("-") && pageWords.containsKey(previous + lineWords.getFirst())) {
                    result.set(result.size() - 1, previous + lineWords.removeFirst());
                }
            }
            result.addAll(lineWords);
        }
        return result;
    }

    private static String squeeze(String text) {
        return WHITESPACE.matcher(normalize(text)).replaceAll("");
    }

    /** Occurrences of each item, in the order the items first appear. */
    private static Map<String, Integer> count(List<String> items) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String item : items) {
            counts.merge(item, 1, Integer::sum);
        }
        return counts;
    }

    /** Items with more occurrences in {@code a} than in {@code b}, each listed once per extra occurrence. */
    private static List<String> difference(Map<String, Integer> a, Map<String, Integer> b) {
        List<String> result = new ArrayList<>();
        a.forEach((item, times) ->
                result.addAll(Collections.nCopies(Math.max(0, times - b.getOrDefault(item, 0)), item)));
        return result;
    }
}
