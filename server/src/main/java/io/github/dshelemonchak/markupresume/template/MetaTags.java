package io.github.dshelemonchak.markupresume.template;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The meta tags a CV document carries in the resume: namespace, such as resume:template (ADR-0017). */
public final class MetaTags {

    private static final Pattern META_TAG = Pattern.compile("<meta\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ATTRIBUTE =
            Pattern.compile("([a-z:-]+)\\s*=\\s*(\"([^\"]*)\"|'([^']*)')", Pattern.CASE_INSENSITIVE);
    private static final Pattern ENTITY = Pattern.compile("&(amp|lt|gt|quot|apos|#39);");
    private static final Map<String, String> ENTITIES =
            Map.of("amp", "&", "lt", "<", "gt", ">", "quot", "\"", "apos", "'", "#39", "'");

    private MetaTags() {}

    /**
     * The content of the first {@code <meta name="…" content="…">} with this name. Attribute order and quote style
     * do not matter. None when the tag is absent or its content is empty.
     */
    public static Optional<String> read(String html, String name) {
        Matcher tags = META_TAG.matcher(html);
        while (tags.find()) {
            Map<String, String> attributes = attributesOf(tags.group());
            if (!name.equals(attributes.get("name"))) {
                continue;
            }
            String content =
                    decodeEntities(attributes.getOrDefault("content", "")).trim();
            return content.isEmpty() ? Optional.empty() : Optional.of(content);
        }
        return Optional.empty();
    }

    private static Map<String, String> attributesOf(String tag) {
        Map<String, String> attributes = new HashMap<>();
        Matcher found = ATTRIBUTE.matcher(tag);
        while (found.find()) {
            String value = found.group(3) != null ? found.group(3) : found.group(4);
            attributes.put(found.group(1).toLowerCase(), value);
        }
        return attributes;
    }

    private static String decodeEntities(String text) {
        return ENTITY.matcher(text).replaceAll(entity -> Matcher.quoteReplacement(ENTITIES.get(entity.group(1))));
    }
}
