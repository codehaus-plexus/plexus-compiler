package org.codehaus.plexus.compiler.eclipse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.codehaus.plexus.compiler.CompilerConfiguration;
import org.codehaus.plexus.compiler.CompilerMessage;
import org.codehaus.plexus.compiler.CompilerResult;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The compiler is a singleton, so builds that compile several modules at once share one instance.
 */
class EclipseJavaCompilerConcurrencyTest {
    @TempDir
    Path tempDir;

    @ParameterizedTest(name = "errorsAsWarnings: {0}")
    @ValueSource(booleans = {true, false})
    void errorsAsWarningsIsNotSharedBetweenConcurrentCompilations(boolean errorsAsWarnings) throws Exception {
        EclipseJavaCompiler compiler = new EclipseJavaCompiler();
        CompilerConfiguration paused = configuration("paused", errorsAsWarnings);
        paused.setProcessorPathEntries(asList(testClasses().toString()));
        paused.setAnnotationProcessors(new String[] {BlockingProcessor.class.getName()});
        CompilerConfiguration other = configuration("other", !errorsAsWarnings);
        other.setProc("none");

        BlockingProcessor.reset();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<CompilerResult> pausedResult = executor.submit(() -> compiler.performCompile(paused));
            assertTrue(BlockingProcessor.awaitEntered(), "The annotation processor did not run");
            CompilerResult otherResult = compiler.performCompile(other);
            BlockingProcessor.release();

            CompilerResult result = pausedResult.get(60, TimeUnit.SECONDS);

            assertEquals(
                    !errorsAsWarnings, otherResult.isSuccess(), () -> "Other: " + otherResult.getCompilerMessages());

            assertEquals(errorsAsWarnings, result.isSuccess(), () -> "Messages: " + result.getCompilerMessages());
            assertEquals(
                    errorsAsWarnings ? 0 : 1,
                    result.getCompilerMessages().stream()
                            .filter(CompilerMessage::isError)
                            .count());
        } finally {
            BlockingProcessor.release();
            executor.shutdownNow();
        }
    }

    private CompilerConfiguration configuration(String name, boolean errorsAsWarnings) throws Exception {
        Path sources = tempDir.resolve(name + "-src");
        Path output = tempDir.resolve(name + "-classes");
        Files.createDirectories(sources.resolve("demo"));
        Files.createDirectories(output);
        Files.writeString(sources.resolve("demo/Broken.java"), "package demo;\n\npublic class Broken { Missing m; }\n");

        CompilerConfiguration config = new CompilerConfiguration();
        config.setSourceVersion("17");
        config.addSourceLocation(sources.toString());
        config.setOutputLocation(output.toString());
        if (errorsAsWarnings) {
            config.addCompilerCustomArgument("-errorsAsWarnings", null);
        }
        return config;
    }

    private static Path testClasses() throws Exception {
        return Paths.get(BlockingProcessor.class
                .getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
    }
}
