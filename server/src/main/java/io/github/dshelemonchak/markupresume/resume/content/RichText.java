package io.github.dshelemonchak.markupresume.resume.content;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RichText {

    private static final Pattern BOLD = Pattern.compile("\\*\\*(.+?)\\*\\*");

    private RichText() {}

    public record Fragment(String text, boolean bold) {}

    public static List<Fragment> fragments(String markdownLite) {
        if (markdownLite == null || markdownLite.isEmpty()) {
            return List.of();
        }
        List<Fragment> fragments = new ArrayList<>();
        Matcher matcher = BOLD.matcher(markdownLite);
        int last = 0;
        while (matcher.find()) {
            if (matcher.start() > last) {
                fragments.add(new Fragment(markdownLite.substring(last, matcher.start()), false));
            }
            fragments.add(new Fragment(matcher.group(1), true));
            last = matcher.end();
        }
        if (last < markdownLite.length()) {
            fragments.add(new Fragment(markdownLite.substring(last), false));
        }
        return fragments;
    }
}
