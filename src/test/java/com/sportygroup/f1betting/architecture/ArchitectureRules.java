package com.sportygroup.f1betting.architecture;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Source-level dependency guard for the handwritten application packages.
 * Kept on JUnit/JDK APIs so it runs in the ordinary Maven test lifecycle
 * without adding an architecture-test dependency.
 */
final class ArchitectureRules {
    private static final String ROOT = "com.sportygroup.f1betting";
    private static final Pattern PACKAGE = Pattern.compile("(?m)^\\s*package\\s+([\\w.]+)\\s*;");
    private static final Pattern IMPORT = Pattern.compile("(?m)^\\s*import\\s+(?:static\\s+)?([\\w.*]+)\\s*;");
    private static final Pattern QUALIFIED_REFERENCE = Pattern.compile(
            "\\bcom\\.sportygroup\\.f1betting\\.[\\w.]+");

    private ArchitectureRules() {
    }

    static void checkProductionSources(Path sourceRoot) throws IOException {
        List<Source> sources;
        try (Stream<Path> paths = Files.walk(sourceRoot)) {
            sources = paths.filter(path -> path.toString().endsWith(".java"))
                    .map(path -> {
                        try {
                            return new Source(sourceRoot.relativize(path).toString(), read(path));
                        } catch (IOException exception) {
                            throw new SourceReadFailure(exception);
                        }
                    })
                    .toList();
        } catch (SourceReadFailure failure) {
            throw failure.cause;
        }
        check(sources);
    }

    private static String read(Path path) throws IOException {
        return Files.readString(path);
    }

    static void check(List<Source> sources) {
        List<String> violations = new ArrayList<>();
        for (Source source : sources) {
            String packageName = packageName(source.contents);
            String owner = owner(packageName);
            if (isExplicitExclusion(source, packageName)) {
                continue;
            }
            if (owner == null) {
                if (packageName.startsWith(ROOT + ".") && !isPackageInfo(source)) {
                    violations.add(packageName + " (" + source.path + ") is not in a classified architecture package");
                }
                continue;
            }
            List<String> references = new ArrayList<>();
            Matcher imports = IMPORT.matcher(source.contents);
            while (imports.find()) {
                references.add(imports.group(1).replace(".*", ""));
            }
            Matcher qualifiedReferences = QUALIFIED_REFERENCE.matcher(source.contents);
            while (qualifiedReferences.find()) {
                references.add(qualifiedReferences.group());
            }
            for (String reference : references) {
                String target = owner(reference);
                if (reference.startsWith(ROOT + ".") && target == null) {
                    violations.add(packageName + " (" + source.path + ") depends on unclassified package " + reference);
                } else if (target != null && isForbidden(owner, target)) {
                    violations.add(packageName + " (" + source.path + ") depends on " + reference);
                }
            }
        }
        if (!violations.isEmpty()) {
            throw new Violation(String.join(System.lineSeparator(), violations));
        }
    }

    private static String packageName(String source) {
        Matcher matcher = PACKAGE.matcher(source);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static String owner(String packageName) {
        if (packageName.equals(ROOT)) return "application-root";
        if (!packageName.startsWith(ROOT + ".")) {
            return null;
        }
        String relative = packageName.substring(ROOT.length() + 1);
        if (relative.equals("http.generated") || relative.startsWith("http.generated.")) return "generated";
        if (relative.equals("domain") || relative.startsWith("domain.")) return "domain";
        if (relative.equals("service") || relative.startsWith("service.")) return "service";
        if (relative.equals("controller") || relative.startsWith("controller.")) return "controller";
        if (relative.equals("repository") || relative.startsWith("repository.")) return "repository";
        if (relative.equals("provider") || relative.startsWith("provider.")) return "provider";
        return null;
    }

    private static boolean isForbidden(String source, String target) {
        return switch (source) {
            case "controller" -> target.equals("repository") || target.equals("provider");
            case "service" -> target.equals("controller") || target.equals("repository")
                    || target.equals("provider") || target.equals("generated");
            case "repository" -> !target.equals("service") && !target.equals("domain")
                    && !target.equals("repository");
            case "provider" -> !target.equals("service") && !target.equals("domain")
                    && !target.equals("provider");
            case "domain" -> !target.equals("domain");
            case "application-root" -> true;
            default -> false;
        };
    }

    private static boolean isExplicitExclusion(Source source, String packageName) {
        String path = source.path.replace('\\', '/');
        return (packageName.equals(ROOT) && path.equals("com/sportygroup/f1betting/F1BettingApplication.java"))
                || (packageName.equals(ROOT + ".http.generated") || packageName.startsWith(ROOT + ".http.generated."));
    }

    private static boolean isPackageInfo(Source source) {
        return source.path.replace('\\', '/').endsWith("/package-info.java");
    }

    record Source(String path, String contents) {
    }

    static final class Violation extends RuntimeException {
        Violation(String message) {
            super(message);
        }
    }

    private static final class SourceReadFailure extends RuntimeException {
        private final IOException cause;

        private SourceReadFailure(IOException cause) {
            this.cause = cause;
        }
    }
}
