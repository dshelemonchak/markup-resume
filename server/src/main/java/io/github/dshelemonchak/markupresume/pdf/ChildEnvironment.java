package io.github.dshelemonchak.markupresume.pdf;

import java.nio.file.Path;
import java.util.Map;

final class ChildEnvironment {

    private ChildEnvironment() {}

    static ProcessBuilder restrict(ProcessBuilder builder, Path home) {
        Map<String, String> environment = builder.environment();
        environment.clear();
        environment.put("PATH", fromParent("PATH", "/usr/local/bin:/usr/bin:/bin"));
        environment.put("LANG", fromParent("LANG", "C.UTF-8"));
        environment.put("HOME", home.toString());
        return builder;
    }

    private static String fromParent(String name, String fallback) {
        String value = System.getenv(name);
        return value == null ? fallback : value;
    }
}
