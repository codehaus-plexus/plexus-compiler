package org.codehaus.plexus.compiler.eclipse;

import javax.tools.Diagnostic;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.codehaus.plexus.compiler.CompilerConfiguration;
import org.codehaus.plexus.compiler.CompilerMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class EclipseJavaCompilerArgumentsTest {
    @TempDir
    Path tempDir;

    @ParameterizedTest(name = "warnings={0}, deprecation={1}")
    @CsvSource(
            value = {
                "NIL, true, -warn:+deprecation",
                "NIL, false, -warn:-deprecation",
                "'', true, -warn:+deprecation",
                "unused, true, '-warn:unused,,+deprecation'",
                "unused, false, '-warn:unused,,-deprecation'"
            },
            nullValues = "NIL")
    void warnArgumentCombinesWarningsAndDeprecation(String warnings, boolean deprecation, String expected) {
        CompilerConfiguration config = new CompilerConfiguration();
        config.setShowWarnings(true);
        config.setWarnings(warnings);
        config.setShowDeprecation(deprecation);
        List<String> args = new ArrayList<>();

        EclipseJavaCompiler.addWarningArgument(config, args);

        assertEquals(List.of(expected), args);
    }

    @Test
    void warnNoneWhenWarningsAreHidden() {
        CompilerConfiguration config = new CompilerConfiguration();
        config.setShowWarnings(false);
        config.setWarnings("unused");
        List<String> args = new ArrayList<>();

        EclipseJavaCompiler.addWarningArgument(config, args);

        assertEquals(List.of("-warn:none"), args);
    }

    @Test
    void decodeVersionMapsOnePointNineToNine() {
        EclipseJavaCompiler compiler = new EclipseJavaCompiler();

        assertEquals("9", compiler.decodeVersion("1.9"));
        assertEquals("1.8", compiler.decodeVersion("1.8"));
        assertEquals("17", compiler.decodeVersion("17"));
        assertNull(compiler.decodeVersion(null));
        assertNull(compiler.decodeVersion(""));
    }

    @Test
    void convertMapsEveryDiagnosticKind() {
        assertEquals(CompilerMessage.Kind.ERROR, EclipseJavaCompiler.convert(Diagnostic.Kind.ERROR, false));
        assertEquals(CompilerMessage.Kind.WARNING, EclipseJavaCompiler.convert(Diagnostic.Kind.ERROR, true));
        assertEquals(CompilerMessage.Kind.WARNING, EclipseJavaCompiler.convert(Diagnostic.Kind.WARNING, false));
        assertEquals(CompilerMessage.Kind.WARNING, EclipseJavaCompiler.convert(Diagnostic.Kind.WARNING, true));
        assertEquals(
                CompilerMessage.Kind.MANDATORY_WARNING,
                EclipseJavaCompiler.convert(Diagnostic.Kind.MANDATORY_WARNING, false));
        assertEquals(CompilerMessage.Kind.NOTE, EclipseJavaCompiler.convert(Diagnostic.Kind.NOTE, false));
        assertEquals(CompilerMessage.Kind.OTHER, EclipseJavaCompiler.convert(Diagnostic.Kind.OTHER, false));
        assertEquals(CompilerMessage.Kind.OTHER, EclipseJavaCompiler.convert(null, false));
        assertEquals(CompilerMessage.Kind.OTHER, EclipseJavaCompiler.convert(null, true));
    }

    @Test
    void invalidEncodingIsRejectedByEcjAfterCharsetFallback() throws Exception {
        Path source = tempDir.resolve("src/demo/Plain.java");
        Files.createDirectories(source.getParent());
        Files.write(source, "package demo;\n\npublic class Plain {}\n".getBytes(StandardCharsets.US_ASCII));
        Path output = tempDir.resolve("classes");
        Files.createDirectories(output);
        CompilerConfiguration config = new CompilerConfiguration();
        config.setSourceVersion("17");
        config.addSourceLocation(tempDir.resolve("src").toString());
        config.setOutputLocation(output.toString());
        config.addCompilerCustomArgument("-encoding", "no such charset!");

        // The fallback to the default charset only covers the file manager; ECJ still rejects the option itself.
        EcjFailureException e =
                assertThrows(EcjFailureException.class, () -> new EclipseJavaCompiler().performCompile(config));

        assertTrue(e.getMessage().contains("no such charset!"), e.getMessage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("lastLines")
    void getLastLinesKeepsTheLastNonEmptyLines(String name, String text, int lines, String... expectedLines) {
        String expected = Arrays.stream(expectedLines)
                .map(line -> line + System.lineSeparator())
                .collect(Collectors.joining());

        assertEquals(expected, EclipseJavaCompiler.getLastLines(text, lines));
    }

    static Stream<Arguments> lastLines() {
        return Stream.of(
                arguments("unix line ends", "a\nb\nc\n", 2, new String[] {"b", "c"}),
                arguments("windows line ends", "a\r\nb\r\nc\r\n", 2, new String[] {"b", "c"}),
                arguments("old mac line ends", "a\rb\rc\r", 2, new String[] {"b", "c"}),
                arguments("mixed line ends", "a\r\nb\rc\nd", 3, new String[] {"b", "c", "d"}),
                arguments("empty lines are skipped", "a\n\n\nb\n\n", 2, new String[] {"a", "b"}),
                arguments("fewer lines than requested", "a\nb", 5, new String[] {"a", "b"}),
                arguments("exactly n lines", "a\nb\nc", 3, new String[] {"a", "b", "c"}),
                arguments("single line", "only", 1, new String[] {"only"}),
                arguments("empty text", "", 3, new String[0]));
    }
}
