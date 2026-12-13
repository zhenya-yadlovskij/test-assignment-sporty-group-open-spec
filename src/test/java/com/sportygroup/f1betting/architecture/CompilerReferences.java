package com.sportygroup.f1betting.architecture;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import com.sun.source.util.TreeScanner;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import javax.tools.SimpleJavaFileObject;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

/** Resolves source references with javac rather than guessing from import spelling. */
final class CompilerReferences {
    /** Prevents construction of this compiler-backed analysis utility. */
    private CompilerReferences() {}

    /**
     * Source facts extracted for layer checks.
     * @param packageName declared package
     * @param references imported and qualified application references
     * @param interfaces top-level interfaces
     * @param classes top-level classes
     * @param nestedClasses concrete classes nested in interfaces
     * @param plainPackageInfo whether the unit has no annotations, imports or type declarations
     */
    record Parsed(String packageName, List<String> references, List<String> interfaces,
                  List<String> classes, List<String> nestedClasses, boolean plainPackageInfo) {}

    /** Parses source fixtures and extracts package, type and reference facts. */
    static Map<ArchitectureRules.Source, Parsed> parse(List<ArchitectureRules.Source> sources) {
        var compiler = ToolProvider.getSystemJavaCompiler();
        var files = new ArrayList<SimpleJavaFileObject>();
        for (int i = 0; i < sources.size(); i++) {
            var source = sources.get(i);
            files.add(new SimpleJavaFileObject(URI.create("string:///" + i + "/Source.java"),
                    JavaFileObject.Kind.SOURCE) {
                /** Supplies the in-memory fixture text to javac. */
                @Override public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                    return source.contents();
                }
            });
        }
        var task = (JavacTask) compiler.getTask(null, null, diagnostic -> {}, List.of("-proc:none"), null, files);
        Map<ArchitectureRules.Source, Parsed> result = new HashMap<>();
        try {
            int index = 0;
            for (var unit : task.parse()) {
                var references = new ArrayList<String>();
                var interfaces = new ArrayList<String>();
                var classes = new ArrayList<String>();
                var nestedClasses = new ArrayList<String>();
                String packageName = unit.getPackageName() == null ? "" : unit.getPackageName().toString();
                unit.getImports().forEach(item -> references.add(item.getQualifiedIdentifier().toString()
                        .replaceAll("\\.\\*$", "")));
                var scanner = new TreeScanner<Void, Void>() {
                    /** Collects fully qualified application references in the syntax tree. */
                    @Override public Void visitMemberSelect(com.sun.source.tree.MemberSelectTree node, Void unused) {
                        String name = node.toString();
                        if (name.startsWith("com.sportygroup.f1betting.")) {
                            references.add(name);
                            return null;
                        }
                        return super.visitMemberSelect(node, unused);
                    }
                };
                unit.getPackageAnnotations().forEach(tree -> scanner.scan(tree, null));
                unit.getTypeDecls().forEach(tree -> scanner.scan(tree, null));
                for (var declaration : unit.getTypeDecls()) {
                    if (declaration instanceof com.sun.source.tree.ClassTree type) {
                        String name = packageName + "." + type.getSimpleName();
                        if (type.getKind() == com.sun.source.tree.Tree.Kind.INTERFACE) {
                            interfaces.add(name);
                            for (var member : type.getMembers()) {
                                if (member instanceof com.sun.source.tree.ClassTree nested
                                        && nested.getKind() == com.sun.source.tree.Tree.Kind.CLASS) {
                                    nestedClasses.add(name + "." + nested.getSimpleName());
                                }
                            }
                        } else if (type.getKind() == com.sun.source.tree.Tree.Kind.CLASS) {
                            classes.add(name);
                        }
                    }
                }
                result.put(sources.get(index++), new Parsed(packageName, references, interfaces, classes, nestedClasses,
                        unit.getPackageAnnotations().isEmpty() && unit.getImports().isEmpty()
                                && unit.getTypeDecls().isEmpty()));
            }
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Cannot parse architecture sources", exception);
        }
        return result;
    }

    /** Compiles source fixtures and reports parse, resolution and concrete dependency violations. */
    static List<String> check(List<ArchitectureRules.Source> sources, boolean requireResolution) {
        var compiler = ToolProvider.getSystemJavaCompiler();
        var files = new ArrayList<SimpleJavaFileObject>();
        for (int i = 0; i < sources.size(); i++) {
            var source = sources.get(i);
            var uri = URI.create("string:///" + i + "/" + source.path().replace('\\', '/').replace(" ", "%20"));
            files.add(new SimpleJavaFileObject(uri, javax.tools.JavaFileObject.Kind.SOURCE) {
                /** Supplies the in-memory fixture text to javac. */
                @Override public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                    return source.contents();
                }
            });
        }
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        var violations = new ArrayList<String>();
        try {
            var parser = (JavacTask) compiler.getTask(null, null, diagnostics,
                    List.of("-proc:none"), null, files);
            parser.parse();
            var parseErrors = diagnostics.getDiagnostics().stream()
                    .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                    .map(Object::toString).toList();
            if (!parseErrors.isEmpty()) return parseErrors;
            diagnostics = new DiagnosticCollector<>();
            var task = (JavacTask) compiler.getTask(null, null, diagnostics,
                    List.of("-proc:full"), null, files);
            var units = task.parse();
            task.analyze();
            if (requireResolution) {
                var errors = diagnostics.getDiagnostics().stream()
                        .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                        .map(Object::toString).toList();
                if (!errors.isEmpty()) return errors;
            }
            var trees = Trees.instance(task);
            var throwable = task.getElements().getTypeElement("java.lang.Throwable").asType();
            for (CompilationUnitTree unit : units) {
                if (unit.getPackageName() == null) continue;
                String packageName = unit.getPackageName().toString();
                new TreePathScanner<Void, Void>() {
                    /** Detects exception declarations outside the exceptions package. */
                    @Override public Void visitClass(com.sun.source.tree.ClassTree node, Void unused) {
                        Element element = trees.getElement(getCurrentPath());
                        if (!packageName.equals("com.sportygroup.f1betting.exceptions")
                                && !packageName.startsWith("com.sportygroup.f1betting.exceptions.")
                                && element instanceof TypeElement type
                                && task.getTypes().isSubtype(type.asType(), throwable)) {
                            violations.add(unit.getSourceFile().getName() + " declares exception "
                                    + type.getQualifiedName() + " outside exceptions");
                        }
                        return super.visitClass(node, unused);
                    }

                    /** Resolves references to forbidden concrete service and nested repository types. */
                    @Override public Void scan(com.sun.source.tree.Tree tree, Void unused) {
                        if (tree == null) return null;
                        var parent = getCurrentPath();
                        if (parent != null) {
                            Element element = trees.getElement(new com.sun.source.util.TreePath(parent, tree));
                            if ((packageName.equals("com.sportygroup.f1betting.controller")
                                    || packageName.startsWith("com.sportygroup.f1betting.controller."))
                                    && element instanceof TypeElement type
                                    && (type.getKind() == ElementKind.CLASS
                                        || ((type.getKind() == ElementKind.RECORD || type.getKind() == ElementKind.ENUM)
                                            && implementsServiceContract(type.asType(), task.getTypes(), new java.util.HashSet<>())))
                                    && type.asType().getKind() != javax.lang.model.type.TypeKind.ERROR
                                    && type.getQualifiedName().toString().startsWith("com.sportygroup.f1betting.service.")) {
                                violations.add(unit.getSourceFile().getName() + " depends on concrete service "
                                        + type.getQualifiedName());
                            }
                            if ((packageName.equals("com.sportygroup.f1betting.service")
                                    || packageName.startsWith("com.sportygroup.f1betting.service."))
                                    && element instanceof TypeElement type
                                    && (type.getKind() == ElementKind.CLASS
                                        || ((type.getKind() == ElementKind.RECORD || type.getKind() == ElementKind.ENUM)
                                            && type.getInterfaces().stream().anyMatch(contract ->
                                                contract.toString().startsWith("com.sportygroup.f1betting.repository."))))
                                    && type.getNestingKind().isNested()
                                    && type.getQualifiedName().toString()
                                            .startsWith("com.sportygroup.f1betting.repository.")) {
                                violations.add(unit.getSourceFile().getName() + " depends on " + type.getQualifiedName());
                            }
                        }
                        return super.scan(tree, unused);
                    }
                }.scan(unit, null);
            }
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Cannot analyze architecture sources", exception);
        }
        return violations;
    }

    /** Recursively checks whether a type implements an application service interface. */
    private static boolean implementsServiceContract(javax.lang.model.type.TypeMirror type,
                                                      javax.lang.model.util.Types types,
                                                      java.util.Set<String> visited) {
        if (!visited.add(type.toString())) return false;
        for (var parent : types.directSupertypes(type)) {
            var element = types.asElement(parent);
            if (element instanceof TypeElement declaration
                    && declaration.getKind() == ElementKind.INTERFACE
                    && declaration.getQualifiedName().toString().startsWith("com.sportygroup.f1betting.service.")) {
                return true;
            }
            if (implementsServiceContract(parent, types, visited)) return true;
        }
        return false;
    }
}
