package com.sportygroup.f1betting.architecture;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Source-level dependency guard for the handwritten application packages.
 * Kept on JUnit/JDK APIs so it runs in the ordinary Maven test lifecycle
 * without adding an architecture-test dependency.
 */
final class ArchitectureRules {
    /** Root package used to classify application dependencies. */
    private static final String ROOT = "com.sportygroup.f1betting";

    /** Prevents construction of this source-checking utility. */
    private ArchitectureRules() {
    }

    /** Reads handwritten sources from disk and checks them with type resolution enabled. */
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
        check(sources, true);
    }

    /** Reads a source file for architecture analysis. */
    private static String read(Path path) throws IOException {
        return Files.readString(path);
    }

    /** Checks in-memory source fixtures without requiring all dependencies to resolve. */
    static void check(List<Source> sources) {
        check(sources, false);
    }

    /** Collects compiler and layer-boundary violations from the supplied sources. */
    private static void check(List<Source> sources, boolean requireResolution) {
        List<String> violations = new ArrayList<>();
        violations.addAll(CompilerReferences.check(sources, requireResolution));
        var parsed = CompilerReferences.parse(sources);
        Set<String> repositoryInterfaces = sources.stream()
                .filter(source -> "repository".equals(owner(parsed.get(source).packageName())))
                .flatMap(source -> parsed.get(source).interfaces().stream()).collect(Collectors.toSet());
        Set<String> concreteServices = sources.stream()
                .filter(source -> "service".equals(owner(parsed.get(source).packageName())))
                .flatMap(source -> parsed.get(source).classes().stream())
                .collect(Collectors.toSet());
        Set<String> nestedRepositoryClasses = sources.stream()
                .filter(source -> "repository".equals(owner(parsed.get(source).packageName())))
                .flatMap(source -> parsed.get(source).nestedClasses().stream()).collect(Collectors.toSet());
        for (Source source : sources) {
            String packageName = parsed.get(source).packageName();
            String owner = owner(packageName);
            if (requireResolution && (packageName.equals(ROOT + ".controller.api")
                    || packageName.startsWith(ROOT + ".controller.api.")
                    || packageName.equals(ROOT + ".dto.generated")
                    || packageName.startsWith(ROOT + ".dto.generated."))) {
                violations.add(packageName + " (" + source.path + ") is handwritten source in a generated package");
                continue;
            }
            if (isExplicitExclusion(source, packageName)) {
                continue;
            }
            if (owner == null) {
                boolean plainPackageInfo = source.path.replace('\\', '/').endsWith("/package-info.java")
                        && parsed.get(source).plainPackageInfo();
                if ((requireResolution || packageName.startsWith(ROOT + ".")) && !plainPackageInfo) {
                    violations.add(packageName + " (" + source.path + ") is not in a classified architecture package");
                }
                continue;
            }
            for (String reference : parsed.get(source).references()) {
                String target = owner(reference);
                if (reference.startsWith(ROOT + ".") && target == null) {
                    violations.add(packageName + " (" + source.path + ") depends on unclassified package " + reference);
                } else if (owner.equals("controller") && concreteServices.stream()
                        .anyMatch(type -> reference.equals(type) || reference.startsWith(type + "."))) {
                    violations.add(packageName + " (" + source.path + ") depends on concrete service " + reference);
                } else if (target != null && isForbidden(owner, target)
                        && !(owner.equals("service") && target.equals("repository")
                        && repositoryInterfaces.stream().anyMatch(contract ->
                                (reference.equals(contract) || reference.startsWith(contract + "."))
                                && nestedRepositoryClasses.stream().noneMatch(nested ->
                                        reference.equals(nested) || reference.startsWith(nested + "."))))) {
                    violations.add(packageName + " (" + source.path + ") depends on " + reference);
                }
            }
        }
        if (!violations.isEmpty()) {
            throw new Violation(String.join(System.lineSeparator(), violations));
        }
    }

    /** Maps an application package or qualified name to its architecture layer. */
    private static String owner(String packageName) {
        if (packageName.equals(ROOT)) return "application-root";
        if (!packageName.startsWith(ROOT + ".")) {
            return null;
        }
        String relative = packageName.substring(ROOT.length() + 1);
        if (relative.equals("dto.generated") || relative.startsWith("dto.generated.")) return "generated";
        if (relative.equals("utils.validator") || relative.startsWith("utils.validator.")) return "validator";
        if (relative.equals("exceptions") || relative.startsWith("exceptions.")) return "exceptions";
        if (relative.equals("domain") || relative.startsWith("domain.")) return "domain";
        if (relative.equals("service") || relative.startsWith("service.")) return "service";
        if (relative.equals("controller") || relative.startsWith("controller.")) return "controller";
        if (relative.equals("repository") || relative.startsWith("repository.")) return "repository";
        if (relative.equals("provider") || relative.startsWith("provider.")) return "provider";
        return null;
    }

    /** Evaluates whether the dependency matrix forbids a layer-to-layer reference. */
    private static boolean isForbidden(String source, String target) {
        if (target.equals("exceptions")) return false;
        return switch (source) {
            case "controller" -> target.equals("repository") || target.equals("provider");
            case "service" -> target.equals("controller") || target.equals("repository")
                    || target.equals("provider") || target.equals("generated");
            case "repository" -> !target.equals("service") && !target.equals("domain")
                    && !target.equals("repository");
            case "provider" -> !target.equals("service") && !target.equals("domain")
                    && !target.equals("provider");
            case "domain" -> !target.equals("domain");
            case "validator" -> target.equals("controller") || target.equals("provider")
                    || target.equals("generated");
            case "exceptions" -> true;
            case "application-root" -> true;
            default -> false;
        };
    }

    /** Identifies the bootstrap and generated source exclusions. */
    private static boolean isExplicitExclusion(Source source, String packageName) {
        String path = source.path.replace('\\', '/');
        return (packageName.equals(ROOT) && path.equals("com/sportygroup/f1betting/F1BettingApplication.java"))
                || packageName.equals(ROOT + ".controller.api") || packageName.startsWith(ROOT + ".controller.api.")
                || packageName.equals(ROOT + ".dto.generated") || packageName.startsWith(ROOT + ".dto.generated.");
    }

    /**
     * Source text and its relative path for architecture checking.
     * @param path source path used in diagnostics
     * @param contents Java source text
     */
    record Source(String path, String contents) {
    }

    /** Reports one or more architecture violations. */
    static final class Violation extends RuntimeException {
        /** Creates a violation containing the collected diagnostics. */
        Violation(String message) {
            super(message);
        }
    }

    /** Carries an I/O failure out of the source-stream mapping operation. */
    private static final class SourceReadFailure extends RuntimeException {
        /** Original file-reading failure. */
        private final IOException cause;

        /** Wraps the checked exception for propagation through the stream. */
        private SourceReadFailure(IOException cause) {
            this.cause = cause;
        }
    }
}
