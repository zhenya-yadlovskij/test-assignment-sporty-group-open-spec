package com.sportygroup.f1betting.architecture;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sun.source.tree.ClassTree;
import com.sun.source.doctree.ParamTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.lang.model.element.Modifier;
import com.sun.source.tree.Tree;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks documentation on handwritten and regenerated Java declarations. */
class GeneratedJavaDocTest {
  /** Every generated type and explicitly declared member has a JavaDoc comment. */
  @Test
  void generatedDeclarationsHaveJavaDocs() throws Exception {
    checkSources(Path.of("target/generated-sources/openapi/src/main/java"));
  }

  /** Handwritten production declarations have documentation at every visibility. */
  @Test
  void productionDeclarationsHaveJavaDocs() throws Exception {
    checkSources(Path.of("src/main/java"));
  }

  /** Handwritten test declarations have documentation at every visibility. */
  @Test
  void testDeclarationsHaveJavaDocs() throws Exception {
    checkSources(Path.of("src/test/java"));
  }

  /** Local named classes are checked even when declared inside a method body. */
  @Test
  void rejectsUndocumentedLocalClass(@TempDir Path root) throws Exception {
    Files.writeString(root.resolve("Example.java"), """
        /** Example type. */
        class Example {
          /** Runs the example. */
          void run() { class Local {} }
        }
        """);
    assertThrows(AssertionError.class, () -> checkSources(root));
  }

  /** Methods in anonymous class bodies are checked without requiring a type comment. */
  @Test
  void rejectsUndocumentedAnonymousMethod(@TempDir Path root) throws Exception {
    Files.writeString(root.resolve("Example.java"), """
        /** Example type. */
        class Example {
          /** Runs the example. */
          void run() { new Object() { void helper() {} }; }
        }
        """);
    assertThrows(AssertionError.class, () -> checkSources(root));
  }

  /** Anonymous classes need no type comment when their declared methods are documented. */
  @Test
  void acceptsDocumentedAnonymousMembers(@TempDir Path root) throws Exception {
    Files.writeString(root.resolve("Example.java"), """
        /** Example type. */
        class Example {
          /** Runs the example. */
          void run() { new Object() {
            /** Helps run the example. */
            void helper() {}
          }; }
        }
        """);
    checkSources(root);
  }

  /** Record components may be documented by their enclosing record's parameter tags. */
  @Test
  void acceptsRecordComponentParameterDocumentation(@TempDir Path root) throws Exception {
    Files.writeString(root.resolve("Example.java"), """
        /**
         * Example value.
         * @param value the example value
         */
        record Example(String value) {}
        """);
    checkSources(root);
  }

  /** Checks the Java declarations under one source root. */
  private static void checkSources(Path root) throws Exception {
    List<Path> files;
    try (var paths = Files.walk(root)) {
      files = paths.filter(path -> path.toString().endsWith(".java")).toList();
    }
    assertTrue(!files.isEmpty(), () -> "No Java sources found under " + root);
    var compiler = ToolProvider.getSystemJavaCompiler();
    try (var manager = compiler.getStandardFileManager(null, null, null)) {
      var task = (JavacTask) compiler.getTask(null, manager, null, List.of("-proc:none"), null,
          manager.getJavaFileObjectsFromPaths(files));
      var docs = DocTrees.instance(task);
      List<String> missing = new ArrayList<>();
      for (CompilationUnitTree unit : task.parse()) {
        new TreePathScanner<Void, Void>() {
          /** Checks named classes while descending into all class bodies. */
          @Override
          public Void visitClass(ClassTree type, Void unused) {
            if (!type.getSimpleName().isEmpty()) {
              check(getCurrentPath(), docs, missing);
            }
            return super.visitClass(type, unused);
          }

          /** Checks methods and constructors wherever their enclosing class occurs. */
          @Override
          public Void visitMethod(MethodTree method, Void unused) {
            check(getCurrentPath(), docs, missing);
            return super.visitMethod(method, unused);
          }

          /** Checks fields and enum constants, but not parameters or local variables. */
          @Override
          public Void visitVariable(VariableTree variable, Void unused) {
            TreePath parent = getCurrentPath().getParentPath();
            if (parent.getLeaf() instanceof ClassTree type
                && !(type.getKind() == Tree.Kind.RECORD
                    && !variable.getModifiers().getFlags().contains(Modifier.STATIC)
                    && recordComponentDocumented(parent, variable, docs))) {
              check(getCurrentPath(), docs, missing);
            }
            return super.visitVariable(variable, unused);
          }
        }.scan(unit, null);
      }
      assertTrue(missing.isEmpty(), () -> "Missing JavaDocs:\n" + String.join("\n", missing));
    }
  }

  /** Recognizes standard record component documentation on the enclosing record. */
  private static boolean recordComponentDocumented(TreePath record, VariableTree component,
      DocTrees docs) {
    var comment = docs.getDocCommentTree(record);
    return comment != null && comment.getBlockTags().stream()
        .filter(ParamTree.class::isInstance)
        .map(ParamTree.class::cast)
        .anyMatch(tag -> !tag.isTypeParameter()
            && tag.getName().getName().contentEquals(component.getName())
            && !tag.getDescription().isEmpty());
  }

  /** Records a declaration whose source has no attached documentation comment. */
  private static void check(TreePath path, DocTrees docs, List<String> missing) {
    if (docs.getDocCommentTree(path) == null) {
      missing.add(path.getCompilationUnit().getSourceFile().getName() + ": " + path.getLeaf());
    }
  }
}
