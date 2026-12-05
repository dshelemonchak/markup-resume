package io.github.dshelemonchak.markupresume.pdf;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

/**
 * Reads fonts, text and links out of a PDF with poppler's command-line tools, installed in the image (ADR-0009):
 * pdffonts for the fonts, pdftotext -raw for the text in content-stream order, pdftohtml -xml for the links.
 */
@Component
public class PopplerPdfInspector {

    private static final Pattern LINK = Pattern.compile("<a href=\"([^\"]*)\"");

    public PdfFacts inspect(byte[] pdf) throws IOException, InterruptedException {
        Path dir = Files.createTempDirectory("markup-resume-pdf-");
        try {
            String file = dir.resolve("resume.pdf").toString();
            Files.write(Path.of(file), pdf);
            return new PdfFacts(
                    parseFonts(run("pdffonts", file)),
                    run("pdftotext", "-raw", "-enc", "UTF-8", file, "-"),
                    parseLinks(run("pdftohtml", "-xml", "-i", "-stdout", "-q", file)));
        } finally {
            FileSystemUtils.deleteRecursively(dir);
        }
    }

    /**
     * pdffonts prints a header, a dashed line, then one font per line: name, type (may contain spaces), encoding,
     * emb, sub, uni, object, generation.
     */
    static List<PdfFacts.Font> parseFonts(String output) {
        List<String> lines = output.lines().toList();
        int start = 0;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith("---")) {
                start = i + 1;
                break;
            }
        }
        return lines.subList(start, lines.size()).stream()
                .filter(line -> !line.isBlank())
                .map(line -> {
                    String[] fields = line.trim().split("\\s+");
                    int n = fields.length;
                    return new PdfFacts.Font(
                            fields[0],
                            String.join(" ", Arrays.asList(fields).subList(1, Math.max(1, n - 6))),
                            fields[n - 5].equals("yes"),
                            fields[n - 3].equals("yes"));
                })
                .toList();
    }

    /** pdftohtml -xml marks a link's text as {@code <a href="…">}. */
    static List<String> parseLinks(String xml) {
        return LINK.matcher(xml).results().map(link -> decodeXml(link.group(1))).toList();
    }

    private static String decodeXml(String text) {
        return text.replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&");
    }

    /** The command's standard output; a command that fails is an error, as with execFile in the Node app. */
    private static String run(String... command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int exit = process.waitFor();
        if (exit != 0) {
            throw new IOException(command[0] + " exited with code " + exit);
        }
        return output;
    }
}
