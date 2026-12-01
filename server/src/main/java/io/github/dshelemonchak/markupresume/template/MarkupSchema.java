package io.github.dshelemonchak.markupresume.template;

import java.util.List;
import java.util.Map;

/**
 * The markup a template accepts, as its {@code schema.json} says: every element in the page carries one class from
 * {@code classes} (plus its kind class, where the rule asks for one), or no class and a tag from
 * {@code plainElements}. Jackson keeps the order of the file, so the first rule without parents is the page.
 */
public record MarkupSchema(List<String> plainElements, Map<String, ClassRule> classes) {

    /**
     * Where one class of the template may sit: on which tags, in which classed ancestor (none for the page), the
     * class that must open it ({@code first}, null when any child may) and the kind classes exactly one of which
     * goes on the same element.
     */
    public record ClassRule(List<String> tags, List<String> parents, String first, List<String> oneOf) {

        public ClassRule {
            // The only fields a schema.json leaves out are first and oneOf.
            oneOf = oneOf == null ? List.of() : oneOf;
        }
    }
}
