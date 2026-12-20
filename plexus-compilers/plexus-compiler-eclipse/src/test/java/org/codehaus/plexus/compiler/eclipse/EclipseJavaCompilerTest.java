package org.codehaus.plexus.compiler.eclipse;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.codehaus.plexus.compiler.CompilerConfiguration;
import org.codehaus.plexus.compiler.CompilerResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EclipseJavaCompilerTest {
    @TempDir
    Path tempDir;

    @ParameterizedTest
    @MethodSource("sources")
    void testReorderedSources(List<String> expected, List<String> inputSources) {
        List<String> resorted = EclipseJavaCompiler.resortSourcesToPutModuleInfoFirst(inputSources);

        assertEquals(expected, resorted);
    }

    @Test
    void sourcePathIsPassedToEcj() {
        CompilerConfiguration config = new CompilerConfiguration();
        config.addSourceLocation("/src/main/java");
        config.addSourceLocation("/src/generated/java");
        List<String> args = new ArrayList<>();

        EclipseJavaCompiler.addSourcePathArgument(config, args);

        assertEquals(
                asList(
                        "-sourcepath",
                        "/src/main/java" + File.pathSeparator + "/src/generated/java" + File.pathSeparator),
                args);
    }

    @Test
    void noSourcePathArgumentWithoutSourceLocations() {
        List<String> args = new ArrayList<>();

        EclipseJavaCompiler.addSourcePathArgument(new CompilerConfiguration(), args);

        assertTrue(args.isEmpty());
    }

    @Test
    void compilesSourceSubsetWithReferencesToOtherSourcesInSameRoot() throws Exception {
        Path sourceDirectory = tempDir.resolve("subset-src");
        Files.createDirectories(sourceDirectory.resolve("demo"));
        Files.writeString(sourceDirectory.resolve("demo/A.java"), "package demo;\n\npublic class A { B b; }\n");
        Files.writeString(sourceDirectory.resolve("demo/B.java"), "package demo;\n\npublic class B {}\n");

        Path outputDirectory = tempDir.resolve("subset-classes");
        Files.createDirectories(outputDirectory);

        CompilerConfiguration config = new CompilerConfiguration();
        config.setSourceVersion("17");
        config.addSourceLocation(sourceDirectory.toString());
        config.addInclude("demo/A.java");
        config.setOutputLocation(outputDirectory.toString());

        CompilerResult result = new EclipseJavaCompiler().performCompile(config);

        assertTrue(result.isSuccess(), () -> "Compilation failed: " + result.getCompilerMessages());
        assertTrue(Files.exists(outputDirectory.resolve("demo/A.class")));
    }

    @Test
    void procNoneDisablesAnnotationProcessorDiscoveryWithoutExplicitProcessors() throws Exception {
        Path sourceDirectory = tempDir.resolve("src");
        Path sourceFile = sourceDirectory.resolve("demo/Example.java");
        Files.createDirectories(sourceFile.getParent());
        Files.writeString(sourceFile, "package demo;\n\npublic class Example {}\n");

        Path outputDirectory = tempDir.resolve("classes");
        Files.createDirectories(outputDirectory);
        Path serviceFile = outputDirectory.resolve("META-INF/services/javax.annotation.processing.Processor");
        Files.createDirectories(serviceFile.getParent());
        Files.writeString(serviceFile, "demo.MissingProcessor\n");

        CompilerConfiguration config = new CompilerConfiguration();
        config.setSourceVersion("17");
        config.addSourceLocation(sourceDirectory.toString());
        config.setOutputLocation(outputDirectory.toString());
        config.setProc("none");

        CompilerResult result = new EclipseJavaCompiler().performCompile(config);

        assertTrue(result.isSuccess(), () -> "Compilation failed: " + result.getCompilerMessages());
        assertTrue(Files.exists(outputDirectory.resolve("demo/Example.class")), "Sources should still be compiled");
    }

    @Test
    void procOnlyIsPassedToEcjWithoutExplicitProcessors() throws Exception {
        Path sourceDirectory = tempDir.resolve("src");
        Path sourceFile = sourceDirectory.resolve("demo/Only.java");
        Files.createDirectories(sourceFile.getParent());
        Files.writeString(sourceFile, "package demo;\n\npublic class Only {}\n");

        Path outputDirectory = tempDir.resolve("only-classes");
        Files.createDirectories(outputDirectory);

        CompilerConfiguration config = new CompilerConfiguration();
        config.setSourceVersion("17");
        config.addSourceLocation(sourceDirectory.toString());
        config.setOutputLocation(outputDirectory.toString());
        config.setProc("only");

        CompilerResult result = new EclipseJavaCompiler().performCompile(config);

        assertTrue(result.isSuccess(), () -> "Compilation failed: " + result.getCompilerMessages());
        assertFalse(
                Files.exists(outputDirectory.resolve("demo/Only.class")),
                "-proc:only should run annotation processing without compiling sources");
    }

    @ParameterizedTest(name = "service file: {0}, -processor: {1}")
    @CsvSource({"true, false, true", "false, true, true", "false, false, false"})
    void processorIsLoadedFromProcessorPath(boolean withServiceFile, boolean explicitProcessor, boolean generates)
            throws Exception {
        Path processorPath = compileProcessor(withServiceFile);
        Path generatedSources = tempDir.resolve("generated-sources");
        writeSource("Annotated", "package demo;\n\npublic class Annotated {}\n".getBytes(StandardCharsets.UTF_8));
        CompilerConfiguration config = configuration();
        config.setProcessorPathEntries(asList(processorPath.toString()));
        config.setGeneratedSourcesDirectory(generatedSources.toFile());
        if (explicitProcessor) {
            config.setAnnotationProcessors(new String[] {PROCESSOR});
        }

        CompilerResult result = new EclipseJavaCompiler().performCompile(config);

        assertTrue(result.isSuccess(), () -> "Compilation failed: " + result.getCompilerMessages());
        assertEquals(generates, Files.exists(generatedSources.resolve("demo/Generated.java")), "generated source");
        assertEquals(generates, Files.exists(outputDirectory().resolve("demo/Generated.class")), "generated class");
    }

    @ParameterizedTest(name = "release: {0}")
    @NullSource
    @ValueSource(strings = "17")
    void processorRunsWithoutSourceVersion(String release) throws Exception {
        Path processorPath = compileProcessor(true);
        Path generatedSources = tempDir.resolve("generated-sources");
        writeSource("Annotated", "package demo;\n\npublic class Annotated {}\n".getBytes(StandardCharsets.UTF_8));
        CompilerConfiguration config = configuration();
        config.setSourceVersion(null);
        config.setReleaseVersion(release);
        config.setProcessorPathEntries(asList(processorPath.toString()));
        config.setGeneratedSourcesDirectory(generatedSources.toFile());

        CompilerResult result = new EclipseJavaCompiler().performCompile(config);

        assertTrue(result.isSuccess(), () -> "Compilation failed: " + result.getCompilerMessages());
        assertTrue(Files.exists(generatedSources.resolve("demo/Generated.java")), "generated source");
    }

    @Test
    void sourceEncodingIsUsedToReadSources() throws Exception {
        // UTF-16BE is nobody's default charset, so the source only compiles if -encoding reaches ECJ.
        writeSource(
                "Text",
                "package demo;\n\npublic class Text { public static final String VALUE = \"\u00e9\"; }\n"
                        .getBytes(StandardCharsets.UTF_16BE));
        CompilerConfiguration config = configuration();
        config.setSourceEncoding("UTF-16BE");

        CompilerResult result = new EclipseJavaCompiler().performCompile(config);

        assertTrue(result.isSuccess(), () -> "Compilation failed: " + result.getCompilerMessages());
        try (URLClassLoader loader =
                new URLClassLoader(new URL[] {outputDirectory().toUri().toURL()}, null)) {
            assertEquals(
                    "\u00e9", loader.loadClass("demo.Text").getField("VALUE").get(null));
        }
    }

    @Test
    void replaceProcessorPathOptionIsRecognizedWithAndWithoutDash() {
        CompilerConfiguration config = new CompilerConfiguration();
        assertFalse(EclipseJavaCompiler.isReplaceProcessorPath(config));

        config.addCompilerCustomArgument("replaceProcessorPathWithProcessorModulePath", null);
        assertTrue(EclipseJavaCompiler.isReplaceProcessorPath(config));

        config = new CompilerConfiguration();
        config.addCompilerCustomArgument("-replaceProcessorPathWithProcessorModulePath", null);
        assertTrue(EclipseJavaCompiler.isReplaceProcessorPath(config));
    }

    private static final String PROCESSOR = "demo.processor.GeneratingProcessor";

    /**
     * Compiles an annotation processor that generates {@code demo.Generated} into its own directory. It is
     * compiled at test time so that the test class loader, which ECJ uses as the parent of its processor
     * class loader, cannot see it.
     */
    private Path compileProcessor(boolean withServiceFile) throws Exception {
        Path sourceDirectory = tempDir.resolve("processor-src");
        Path processorPath = tempDir.resolve("processor-path");
        Path source = sourceDirectory.resolve("demo/processor/GeneratingProcessor.java");
        Files.createDirectories(source.getParent());
        Files.createDirectories(processorPath);
        Files.writeString(source, """
                package demo.processor;

                import java.io.IOException;
                import java.io.UncheckedIOException;
                import java.io.Writer;
                import java.util.Set;
                import javax.annotation.processing.AbstractProcessor;
                import javax.annotation.processing.RoundEnvironment;
                import javax.annotation.processing.SupportedAnnotationTypes;
                import javax.lang.model.SourceVersion;
                import javax.lang.model.element.TypeElement;

                @SupportedAnnotationTypes("*")
                public class GeneratingProcessor extends AbstractProcessor {
                    // Later rounds see the generated type as a new root; creating it again would fail.
                    private boolean generated;

                    @Override
                    public SourceVersion getSupportedSourceVersion() {
                        return SourceVersion.latestSupported();
                    }

                    @Override
                    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
                        if (!generated && !roundEnv.processingOver()) {
                            generated = true;
                            try (Writer writer = processingEnv.getFiler().createSourceFile("demo.Generated").openWriter()) {
                                writer.write("package demo;\\n\\npublic class Generated {}\\n");
                            } catch (IOException e) {
                                throw new UncheckedIOException(e);
                            }
                        }
                        return false;
                    }
                }
                """);
        CompilerConfiguration config = new CompilerConfiguration();
        config.setSourceVersion("17");
        config.addSourceLocation(sourceDirectory.toString());
        config.setOutputLocation(processorPath.toString());
        CompilerResult result = new EclipseJavaCompiler().performCompile(config);
        assertTrue(result.isSuccess(), () -> "Processor compilation failed: " + result.getCompilerMessages());

        if (withServiceFile) {
            Path serviceFile = processorPath.resolve("META-INF/services/javax.annotation.processing.Processor");
            Files.createDirectories(serviceFile.getParent());
            Files.writeString(serviceFile, PROCESSOR + "\n");
        }
        return processorPath;
    }

    private void writeSource(String type, byte[] content) throws Exception {
        Path source = tempDir.resolve("src/demo/" + type + ".java");
        Files.createDirectories(source.getParent());
        Files.write(source, content);
    }

    private CompilerConfiguration configuration() throws Exception {
        Files.createDirectories(outputDirectory());
        CompilerConfiguration config = new CompilerConfiguration();
        config.setSourceVersion("17");
        config.addSourceLocation(tempDir.resolve("src").toString());
        config.setOutputLocation(outputDirectory().toString());
        return config;
    }

    private Path outputDirectory() {
        return tempDir.resolve("classes");
    }

    static Stream<Arguments> sources() {
        List<String> expectedOrder = asList("module-info.java", "plexus/A.java", "plexus/B.java", "eclipse/A.java");

        List<String> moduleInfoAlreadyFirst =
                asList("module-info.java", "plexus/A.java", "plexus/B.java", "eclipse/A.java");

        List<String> moduleInfoSomewhereInTheMiddle =
                asList("plexus/A.java", "module-info.java", "plexus/B.java", "eclipse/A.java");

        List<String> moduleInfoAsLast = asList("plexus/A.java", "plexus/B.java", "eclipse/A.java", "module-info.java");

        return Stream.of(
                Arguments.arguments(expectedOrder, moduleInfoAlreadyFirst),
                Arguments.arguments(expectedOrder, moduleInfoSomewhereInTheMiddle),
                Arguments.arguments(expectedOrder, moduleInfoAsLast));
    }
}
