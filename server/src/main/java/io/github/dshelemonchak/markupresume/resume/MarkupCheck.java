package io.github.dshelemonchak.markupresume.resume;

import io.github.dshelemonchak.markupresume.template.MarkupSchema;
import io.github.dshelemonchak.markupresume.template.MarkupSchema.ClassRule;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Attributes;
import org.jsoup.nodes.Comment;
import org.jsoup.nodes.DataNode;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.DocumentType;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;

/**
 * Checks a templated document against the template's schema: every element in the page is either a known class on
 * an allowed tag, inside an allowed parent, or a plain element; nothing else gets in (no scripts, images, inline
 * styles, other style blocks or event handlers). The problems are phrased for whoever wrote the document (often
 * Claude); an empty list means it passes.
 */
final class MarkupCheck {

    private static final Set<String> HEAD_TAGS = Set.of("meta", "title", "style");

    /** The only {@code <meta name>} values a document may carry; anything else, http-equiv above all, is kept out. */
    private static final List<String> META_NAMES = List.of("resume:title", "resume:template", "viewport", "author");

    private static final Map<String, List<String>> ATTRIBUTES = Map.of(
            "*", List.of("class"),
            "a", List.of("class", "href"),
            "time", List.of("class", "datetime"));

    private static final Pattern HREF = Pattern.compile("^(https?:|mailto:|tel:)", Pattern.CASE_INSENSITIVE);
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final int MAX_PROBLEMS = 20;
    private static final int MAX_DEPTH = 50;
    private static final String TOO_DEEP = "The page nests deeper than " + MAX_DEPTH + " levels; flatten it.";

    private MarkupCheck() {}

    static List<String> problemsAgainstSchema(Document document, MarkupSchema schema) {
        List<String> problems = new ArrayList<>();

        checkDoctype(document, problems);
        checkNodeTypes(document, problems);
        checkDocumentElementAttributes(document, problems);

        for (Element element : document.head().children()) {
            if (hasTooManyProblems(problems)) {
                break;
            }
            String tag = element.normalName();
            if (!HEAD_TAGS.contains(tag)) {
                problems.add("<" + tag + "> is not allowed in <head>.");
            } else if (tag.equals("style") && !element.attr("id").equals("resume-lib")) {
                problems.add("<style> is not allowed: the template does all the styling "
                        + "(Markup Résumé adds <style id=\"resume-lib\">).");
            } else if (tag.equals("meta") && !isAllowedMeta(element)) {
                problems.add("<meta> may only carry charset, or name and content with a name of "
                        + String.join(", ", META_NAMES) + ".");
            }
        }

        String pageClass = pageClassOf(schema);
        List<Element> bodyElements = document.body().children();
        if (bodyElements.size() != 1 || !classesOf(bodyElements.getFirst()).contains(pageClass)) {
            problems.add("<body> must hold exactly one element: the page, <main class=\"" + pageClass + "\">.");
        }
        for (Element element : bodyElements) {
            checkElementAndChildren(element, null, 1, schema, problems);
        }

        if (!hasTooManyProblems(problems)) {
            return problems;
        }
        List<String> firstProblems = new ArrayList<>(problems.subList(0, MAX_PROBLEMS));
        firstProblems.add("…and more problems.");
        return firstProblems;
    }

    private static boolean hasTooManyProblems(List<String> problems) {
        return problems.size() > MAX_PROBLEMS;
    }

    private static void checkElementAndChildren(
            Element element, String parentClass, int depth, MarkupSchema schema, List<String> problems) {
        if (hasTooManyProblems(problems)) {
            return;
        }
        if (depth > MAX_DEPTH) {
            addOnce(TOO_DEEP, problems);
            return;
        }
        String tag = element.normalName();
        String inParentClass = inParentClassPhrase(parentClass);
        List<String> ownClasses = classesOf(element);
        List<String> knownClasses =
                ownClasses.stream().filter(schema.classes()::containsKey).toList();
        String ownClass = knownClasses.isEmpty() ? null : knownClasses.getFirst();
        ClassRule rule = ownClass == null ? null : schema.classes().get(ownClass);

        checkAttributes(element, tag, inParentClass, problems);

        if (knownClasses.size() > 1) {
            String listedClasses = knownClasses.stream().map(name -> "." + name).collect(Collectors.joining(" and "));
            problems.add("<" + tag + inParentClass + "> has " + listedClasses + "; use one.");
        }
        for (String name : ownClasses) {
            if (hasTooManyProblems(problems)) {
                return;
            }
            if (!knownClasses.contains(name) && (rule == null || !rule.oneOf().contains(name))) {
                problems.add("Unknown class \"" + name + "\" on <" + tag + inParentClass
                        + ">; use only the classes from read_template.");
            }
        }

        if (rule != null) {
            checkClassRule(element, tag, parentClass, ownClass, rule, schema, problems);
        } else if (parentClass == null) {
            problems.add("<" + tag + "> is outside the page; everything goes inside <main class=\"resume-page\">.");
        } else if (!schema.plainElements().contains(tag)) {
            boolean templateTag = schema.classes().values().stream()
                    .anyMatch(classRule -> classRule.tags().contains(tag));
            if (!templateTag) {
                problems.add("<" + tag + inParentClass + "> is not allowed.");
            } else if (ownClasses.isEmpty()) {
                // With only unknown classes, the "Unknown class" problem above already says what to fix.
                problems.add("<" + tag + inParentClass + "> needs a class from the template.");
            }
        }

        String classForChildren = ownClass != null ? ownClass : parentClass;
        for (Element child : element.children()) {
            checkElementAndChildren(child, classForChildren, depth + 1, schema, problems);
        }
    }

    private static void checkDoctype(Document document, List<String> problems) {
        DocumentType doctype = document.documentType();
        if (doctype == null
                || !doctype.name().equals("html")
                || !doctype.publicId().isEmpty()
                || !doctype.systemId().isEmpty()) {
            problems.add("The doctype must be exactly <!doctype html>, with nothing after html.");
        }
    }

    private static void checkNodeTypes(Document document, List<String> problems) {
        document.nodeStream().takeWhile(node -> !hasTooManyProblems(problems)).forEach(node -> {
            if (node instanceof Comment) {
                addOnce("Comments are not allowed; remove every <!-- … -->.", problems);
            } else if (node instanceof DataNode && !isHeadStyle(node.parent())) {
                addOnce("Script and style content is not allowed; the template does the styling.", problems);
            }
        });
    }

    private static boolean isHeadStyle(Node node) {
        return node instanceof Element element
                && element.normalName().equals("style")
                && element.parent() != null
                && element.parent().normalName().equals("head");
    }

    private static void checkDocumentElementAttributes(Document document, List<String> problems) {
        Element html = document.child(0);
        for (String name : attributeNamesOf(html)) {
            if (hasTooManyProblems(problems)) {
                return;
            }
            if (!name.equals("lang")) {
                problems.add("The " + name + " attribute on <html> is not allowed; it may carry only lang.");
            }
        }
        List<Element> bareElements = new ArrayList<>(List.of(document.head(), document.body()));
        bareElements.addAll(document.head().getElementsByTag("title"));
        for (Element element : bareElements) {
            for (String name : attributeNamesOf(element)) {
                if (hasTooManyProblems(problems)) {
                    return;
                }
                problems.add("The " + name + " attribute on <" + element.normalName() + "> is not allowed.");
            }
        }
    }

    private static List<String> attributeNamesOf(Element element) {
        return element.attributes().asList().stream().map(Attribute::getKey).toList();
    }

    private static void addOnce(String problem, List<String> problems) {
        if (!problems.contains(problem)) {
            problems.add(problem);
        }
    }

    private static void checkClassRule(
            Element element,
            String tag,
            String parentClass,
            String ownClass,
            ClassRule rule,
            MarkupSchema schema,
            List<String> problems) {
        if (!rule.tags().contains(tag)) {
            problems.add(
                    "." + ownClass + " goes on <" + String.join("> or <", rule.tags()) + ">, not on <" + tag + ">.");
        }
        if (!rule.parents().isEmpty() && !rule.parents().contains(parentClass == null ? "" : parentClass)) {
            String allowedParents =
                    rule.parents().stream().map(name -> "." + name).collect(Collectors.joining(" or "));
            String whereItSits = parentClass == null ? "outside the page" : "inside ." + parentClass;
            problems.add("." + ownClass + " is " + whereItSits + "; it belongs in " + allowedParents + ".");
        }
        if (rule.first() != null) {
            List<Element> children = element.children();
            if (children.isEmpty() || !classesOf(children.getFirst()).contains(rule.first())) {
                ClassRule heading = schema.classes().get(rule.first());
                String headingTag = heading == null || heading.tags().isEmpty()
                        ? "h2"
                        : heading.tags().getFirst();
                problems.add("." + ownClass + " must start with its heading, <" + headingTag + " class=\""
                        + rule.first() + "\">.");
            }
        }
        if (!rule.oneOf().isEmpty()) {
            long kindClasses =
                    classesOf(element).stream().filter(rule.oneOf()::contains).count();
            if (kindClasses != 1) {
                problems.add("." + ownClass + inParentClassPhrase(parentClass) + " needs exactly one kind class: "
                        + String.join(", ", rule.oneOf()) + ".");
            }
        }
    }

    private static void checkAttributes(Element element, String tag, String inParentClass, List<String> problems) {
        List<String> allowedAttributes = ATTRIBUTES.getOrDefault(tag, ATTRIBUTES.get("*"));
        for (Attribute attribute : element.attributes()) {
            if (hasTooManyProblems(problems)) {
                return;
            }
            String name = attribute.getKey();
            String value = attribute.getValue();
            if (name.equals("style")) {
                problems.add("The style attribute on <" + tag + inParentClass
                        + "> is not allowed: the template does the styling.");
            } else if (!allowedAttributes.contains(name)) {
                problems.add("The " + name + " attribute on <" + tag + inParentClass + "> is not allowed.");
            } else if (name.equals("href") && !HREF.matcher(value.trim()).find()) {
                problems.add(
                        "The link \"" + value + "\"" + inParentClass + " must start with https://, mailto: or tel:.");
            }
        }
    }

    /**
     * A {@code <meta>} with charset alone, or with exactly name and content and an allowed name. Other attributes
     * would let a document act on its own: {@code <meta http-equiv="refresh">} navigates the viewer away without
     * any script.
     */
    private static boolean isAllowedMeta(Element element) {
        Attributes attributes = element.attributes();
        if (attributes.size() == 1 && attributes.hasKey("charset")) {
            return true;
        }
        return attributes.size() == 2 && attributes.hasKey("content") && META_NAMES.contains(attributes.get("name"));
    }

    /** The page is the one class the schema lets sit in no other: the first such rule, as the file orders them. */
    private static String pageClassOf(MarkupSchema schema) {
        return schema.classes().entrySet().stream()
                .filter(entry -> entry.getValue().parents().isEmpty())
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse("");
    }

    /** How a problem says where an element sits: " in .resume-skills", or nothing when it sits in no class. */
    private static String inParentClassPhrase(String parentClass) {
        return parentClass == null ? "" : " in ." + parentClass;
    }

    private static List<String> classesOf(Element element) {
        String classes = element.attr("class").trim();
        if (classes.isEmpty()) {
            return List.of();
        }
        return Arrays.stream(WHITESPACE.split(classes)).distinct().toList();
    }
}
