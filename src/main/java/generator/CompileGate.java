package generator;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Compiles the generated project with javac before it is handed over. */
public final class CompileGate {

    private CompileGate() { }

    /** Compile errors, empty when everything compiles. */
    public static List<String> compile(Path project, Path classes) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IOException("A JDK is needed, not just a JRE");
        Files.createDirectories(classes);
        DiagnosticCollector<JavaFileObject> found = new DiagnosticCollector<>();
        try (Stream<Path> tree = Files.walk(project.resolve("src"));
             StandardJavaFileManager files = compiler.getStandardFileManager(found, null, null)) {
            List<Path> sources = tree.filter(p -> p.toString().endsWith(".java")).toList();
            compiler.getTask(null, files, found, List.of("-d", classes.toString(), "-classpath", classpath(), "-proc:none"),
                    null, files.getJavaFileObjectsFromPaths(sources)).call();
        }
        return found.getDiagnostics().stream().filter(d -> d.getKind() == Diagnostic.Kind.ERROR)
                .map(d -> (d.getSource() == null ? "" : Path.of(d.getSource().toUri()).getFileName() + ":" + d.getLineNumber() + " ")
                        + d.getMessage(null)).toList();
    }

    /** This program's own libraries. "mvn exec:java" loads them through a class loader instead of java.class.path. */
    static String classpath() {
        List<String> entries = new ArrayList<>(List.of(System.getProperty("java.class.path").split(File.pathSeparator)));
        for (ClassLoader loader = CompileGate.class.getClassLoader(); loader != null; loader = loader.getParent()) {
            if (loader instanceof URLClassLoader urls) {
                for (URL url : urls.getURLs()) if (url.getProtocol().equals("file")) entries.add(Path.of(java.net.URI.create(url.toString().replace(" ", "%20"))).toString());
            }
        }
        return String.join(File.pathSeparator, entries);
    }
}
