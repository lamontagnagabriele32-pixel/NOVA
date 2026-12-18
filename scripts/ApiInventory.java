import com.google.gson.GsonBuilder;
import com.sun.source.tree.ClassTree;
import com.sun.source.util.DocTrees;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
import javax.lang.model.element.*;
import javax.lang.model.util.ElementFilter;
import javax.tools.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Generates the public dev.nova.api inventory using the same Java compiler as NOVA. */
class ApiInventory {
    record Member(String name, String signature, String docs) {}
    record Api(String name, String qualifiedName, String kind, String source, String docs,
               List<Member> members) {}

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]).toAbsolutePath().normalize();
        Path sources = root.resolve("nova-api/src/main/java");
        List<Path> files;
        try (var paths = Files.walk(sources)) {
            files = paths.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var manager = compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8)) {
            var task = (JavacTask) compiler.getTask(null, manager, diagnostics,
                    List.of("-proc:none", "--release", "17", "-classpath", System.getProperty("java.class.path")),
                    null, manager.getJavaFileObjectsFromPaths(files));
            var units = task.parse();
            task.analyze();
            for (var diagnostic : diagnostics.getDiagnostics()) {
                if (diagnostic.getKind() == Diagnostic.Kind.ERROR) throw new IllegalStateException(diagnostic.toString());
            }
            DocTrees docs = DocTrees.instance(task);
            List<Api> apis = new ArrayList<>();
            for (var unit : units) {
                String path = root.relativize(Path.of(unit.getSourceFile().toUri())).toString().replace('\\', '/');
                for (var declaration : unit.getTypeDecls()) {
                    if (declaration instanceof ClassTree && docs.getElement(TreePath.getPath(unit, declaration))
                            instanceof TypeElement type) collect(type, path, docs, apis);
                }
            }
            apis.sort(Comparator.comparing(Api::qualifiedName));
            System.out.println(new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create().toJson(apis));
        }
    }

    private static String comment(DocTrees docs, Element element) {
        var text = docs.getDocCommentTree(element);
        if (text == null) return "";
        String body = text.getFullBody().stream().map(Object::toString).reduce("", String::concat);
        String tags = text.getBlockTags().stream().map(Object::toString).reduce("", (a, b) -> a + "\n" + b);
        return (body + tags).strip();
    }

    private static void collect(TypeElement type, String path, DocTrees docs, List<Api> apis) {
        if (!type.getModifiers().contains(Modifier.PUBLIC)) return;
        List<Member> members = new ArrayList<>();
        for (var element : type.getEnclosedElements()) {
            if (!element.getModifiers().contains(Modifier.PUBLIC)) continue;
            if (element instanceof ExecutableElement method) {
                boolean constructor = method.getKind() == ElementKind.CONSTRUCTOR;
                String name = constructor ? type.getSimpleName().toString() : method.getSimpleName().toString();
                String prefix = method.getModifiers().contains(Modifier.STATIC) ? "static " : "";
                String returnType = constructor ? "" : method.getReturnType() + " ";
                String params = String.join(", ", method.getParameters().stream().map(p -> p.asType() + " " + p.getSimpleName()).toList());
                String thrown = method.getThrownTypes().isEmpty() ? "" : " throws " +
                        String.join(", ", method.getThrownTypes().stream().map(Object::toString).toList());
                members.add(new Member(name, prefix + returnType + name + "(" + params + ")" + thrown, comment(docs, method)));
            } else if (element instanceof VariableElement field) {
                members.add(new Member(field.getSimpleName().toString(), field.asType() + " " + field.getSimpleName(), comment(docs, field)));
            }
        }
        apis.add(new Api(type.getSimpleName().toString(), type.getQualifiedName().toString(),
                type.getKind().name().toLowerCase(Locale.ROOT), path, comment(docs, type), List.copyOf(members)));
        for (var nested : ElementFilter.typesIn(type.getEnclosedElements())) collect(nested, path, docs, apis);
    }
}
