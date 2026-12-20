package org.codehaus.plexus.compiler.javac;

import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.StringReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.codehaus.plexus.compiler.CompilerConfiguration;
import org.codehaus.plexus.compiler.CompilerException;
import org.codehaus.plexus.compiler.CompilerMessage;
import org.codehaus.plexus.compiler.CompilerResult;
import org.codehaus.plexus.compiler.javac.JavacCompiler.JavaVersion;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.Logger;

import static org.codehaus.plexus.compiler.javac.JavacCompiler.Messages.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

/**
 * @author Olivier Lamy
 * @author Alexander Kriegisch
 */
public class JavacCompilerTest extends AbstractJavacCompilerTest {
    private static final String EOL = System.lineSeparator();
    private static final String UNIDENTIFIABLE_LOG_LINES =
            "These log lines should be cut off\n" + "when preceding known error message headers\n";

    @BeforeEach
    @Override
    public void setUp() {
        super.setUp();
        setForceJavacCompilerUse(true);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("testParseModernStream_withAnnotationProcessingErrors_args")
    void testParseModernStream_withAnnotationProcessingErrors(String jdkAndLocale, String stackTraceHeader)
            throws Exception {
        String stackTraceWithHeader = UNIDENTIFIABLE_LOG_LINES + stackTraceHeader + stackTraceAnnotationProcessingError;
        List<CompilerMessage> compilerMessages =
                JavacCompiler.parseModernStream(1, new BufferedReader(new StringReader(stackTraceWithHeader)));

        assertNotNull(compilerMessages);
        assertEquals(1, compilerMessages.size());

        String message = compilerMessages.get(0).getMessage().replaceAll(EOL, "\n");
        // Parser retains stack trace header
        assertTrue(message.startsWith(stackTraceHeader));
        assertTrue(message.endsWith(stackTraceAnnotationProcessingError));
    }

    private static final String stackTraceAnnotationProcessingError =
            "java.lang.IllegalAccessError: class lombok.javac.apt.LombokProcessor (in unnamed module @0x1da51a35) cannot access class com.sun.tools.javac.processing.JavacProcessingEnvironment (in module jdk.compiler) because module jdk.compiler does not export com.sun.tools.javac.processing to unnamed module @0x1da51a35\n"
                    + "\tat lombok.javac.apt.LombokProcessor.getJavacProcessingEnvironment(LombokProcessor.java:433)\n"
                    + "\tat lombok.javac.apt.LombokProcessor.init(LombokProcessor.java:92)\n"
                    + "\tat lombok.core.AnnotationProcessor$JavacDescriptor.want(AnnotationProcessor.java:160)\n"
                    + "\tat lombok.core.AnnotationProcessor.init(AnnotationProcessor.java:213)\n"
                    + "\tat lombok.launch.AnnotationProcessorHider$AnnotationProcessor.init(AnnotationProcessor.java:64)\n"
                    + "\tat jdk.compiler/com.sun.tools.javac.processing.JavacProcessingEnvironment$ProcessorState.<init>(JavacProcessingEnvironment.java:702)\n"
                    + "\tat jdk.compiler/com.sun.tools.javac.processing.JavacProcessingEnvironment$DiscoveredProcessors$ProcessorStateIterator.next(JavacProcessingEnvironment.java:829)\n"
                    + "\tat jdk.compiler/com.sun.tools.javac.processing.JavacProcessingEnvironment.discoverAndRunProcs(JavacProcessingEnvironment.java:925)\n"
                    + "\tat jdk.compiler/com.sun.tools.javac.processing.JavacProcessingEnvironment$Round.run(JavacProcessingEnvironment.java:1269)\n"
                    + "\tat jdk.compiler/com.sun.tools.javac.processing.JavacProcessingEnvironment.doProcessing(JavacProcessingEnvironment.java:1384)\n"
                    + "\tat jdk.compiler/com.sun.tools.javac.main.JavaCompiler.processAnnotations(JavaCompiler.java:1261)\n"
                    + "\tat jdk.compiler/com.sun.tools.javac.main.JavaCompiler.compile(JavaCompiler.java:935)\n"
                    + "\tat jdk.compiler/com.sun.tools.javac.main.Main.compile(Main.java:317)\n"
                    + "\tat jdk.compiler/com.sun.tools.javac.main.Main.compile(Main.java:176)\n"
                    + "\tat jdk.compiler/com.sun.tools.javac.Main.compile(Main.java:64)\n"
                    + "\tat jdk.compiler/com.sun.tools.javac.Main.main(Main.java:50)\n";

    private static Stream<Arguments> testParseModernStream_withAnnotationProcessingErrors_args() {
        return ErrorMessageParserTest.localizedHeaders(ANNOTATION_PROCESSING_ERROR_HEADERS);
    }

    @ParameterizedTest(name = "{0} isOlderOrEqualTo {1} -> {2}")
    @CsvSource({
        "JAVA_1_4, 1.3, false",
        "JAVA_1_4, 1.4, true",
        "JAVA_1_4, 1.4.0_something, true",
        "JAVA_1_5, 1.4, false",
        "JAVA_1_8, 1.8, true",
        "JAVA_1_8, 22.0.2-something, true",
        "JAVA_9, 21.0.13, true",
        "JAVA_9, 21.0.13.1, true",
        "JAVA_9, 1.8.0_512, false",
        "JAVA_1_8, unknown, true"
    })
    void javaVersionPrefixes(JavaVersion version, String otherVersion, boolean expected) {
        assertEquals(expected, version.isOlderOrEqualTo(otherVersion));
    }

    @ParameterizedTest(name = "extract {0} -> {1}")
    @CsvSource({
        "javac 11.0.22, 11.0",
        "11.0.22, 11.0",
        "javac 21, 21",
        "javac 1.8.0_432, 1.8",
        "21.0.13, 21.0",
        "21.0.13.1, 21.0"
    })
    void extractMajorAndMinorVersion(String text, String expected) {
        assertEquals(expected, JavacCompiler.extractMajorAndMinorVersion(text));
    }

    @Test
    void testForkedAndInProcessDiagnosticsAreEqual(@TempDir Path tempDirectory) throws Exception {
        Path sourceDirectory = tempDirectory.resolve("src");
        Files.createDirectories(sourceDirectory);
        Files.write(
                sourceDirectory.resolve("Test.java"),
                Arrays.asList("class Test {", "Object foo() {", " null;", "}", "}"),
                StandardCharsets.UTF_8);

        CompilerResult inProcess = compile(tempDirectory, sourceDirectory, false);
        CompilerResult forked = compile(tempDirectory, sourceDirectory, true);

        assertFalse(inProcess.isSuccess());
        assertFalse(forked.isSuccess());
        assertEquals(1, inProcess.getCompilerMessages().size());
        assertEquals(1, forked.getCompilerMessages().size());

        CompilerMessage inProcessMessage = inProcess.getCompilerMessages().get(0);
        CompilerMessage forkedMessage = forked.getCompilerMessages().get(0);
        assertEquals(getFileName(inProcessMessage.getFile()), getFileName(forkedMessage.getFile()));
        assertEquals(inProcessMessage.getStartLine(), forkedMessage.getStartLine());
        assertEquals(inProcessMessage.getStartColumn(), forkedMessage.getStartColumn());
        assertEquals(inProcessMessage.getMessage(), forkedMessage.getMessage());
    }

    @Test
    void testCommandLineTooLongWhenForking(@TempDir Path tempDirectory) throws Exception {
        Path sourceDirectory = tempDirectory.resolve("src");
        Files.createDirectories(sourceDirectory);
        // enough source files to overflow a command line; the forked javac must read them from an argument file
        int sources = 400;
        for (int i = 0; i < sources; i++) {
            Files.write(
                    sourceDirectory.resolve("Source" + i + ".java"),
                    Arrays.asList("class Source" + i + " {}"),
                    StandardCharsets.UTF_8);
        }

        CompilerResult forked = compile(tempDirectory, sourceDirectory, true);

        assertTrue(forked.isSuccess(), "forked javac failed: " + forked.getCompilerMessages());
        try (Stream<Path> classes = Files.list(tempDirectory.resolve("forked/classes"))) {
            assertEquals(sources, classes.count());
        }
    }

    private static String getFileName(String path) {
        int separator = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return path.substring(separator + 1);
    }

    private CompilerResult compile(Path tempDirectory, Path sourceDirectory, boolean fork) throws Exception {
        return compile(tempDirectory, sourceDirectory, fork, "-Xlint:-options");
    }

    private CompilerResult compile(Path tempDirectory, Path sourceDirectory, boolean fork, String lintArgument)
            throws Exception {
        File buildDirectory =
                tempDirectory.resolve(fork ? "forked" : "in-process").toFile();
        Files.createDirectories(buildDirectory.toPath());

        CompilerConfiguration configuration = new CompilerConfiguration();
        configuration.setFork(fork);
        configuration.setWorkingDirectory(tempDirectory.toFile());
        configuration.setBuildDirectory(buildDirectory);
        configuration.setOutputLocation(new File(buildDirectory, "classes").getAbsolutePath());
        configuration.addSourceLocation(sourceDirectory.toString());
        configuration.setSourceVersion("8");
        configuration.setTargetVersion("8");
        configuration.addCompilerCustomArgument(lintArgument, null);

        return getCompiler().performCompile(configuration);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("quoteArgumentArguments")
    void quoteArgument(String description, String argument, String expected) {
        assertEquals(expected, JavacCompiler.quoteArgument(argument));
    }

    private static Stream<Arguments> quoteArgumentArguments() {
        return Stream.of(
                Arguments.of("empty", "", "\"\""),
                Arguments.of("plain", "-Xlint", "\"-Xlint\""),
                Arguments.of("spaces", "two words", "\"two words\""),
                Arguments.of("double quote", "say \"hello\"", "\"say \\\"hello\\\"\""),
                Arguments.of(
                        "Windows path",
                        "C:\\Program Files\\Java\\bin\\javac.exe",
                        "\"C:\\\\Program Files\\\\Java\\\\bin\\\\javac.exe\""),
                Arguments.of("trailing backslash", "C:\\temp\\", "\"C:\\\\temp\\\\\""),
                Arguments.of("literal backslash-n", "-Dvalue=\\n", "\"-Dvalue=\\\\n\""),
                Arguments.of(
                        "control whitespace",
                        "line1\nline2\rline3\tline4\fline5",
                        "\"line1\\nline2\\rline3\\tline4\\fline5\""),
                Arguments.of("backslash and newline", "line1\\\nline2", "\"line1" + "\\\\" + "\\n" + "line2\""));
    }

    @Test
    void testForkedAndInProcessLintCategoriesAreEqual(@TempDir Path tempDirectory) throws Exception {
        Path sourceDirectory = tempDirectory.resolve("src");
        Files.createDirectories(sourceDirectory);
        Files.write(
                sourceDirectory.resolve("Raw.java"),
                Arrays.asList("class Raw {", " java.util.List raw() {", "  return null;", " }", "}"),
                StandardCharsets.UTF_8);

        CompilerResult inProcess = compile(tempDirectory, sourceDirectory, false, "-Xlint:-options,rawtypes");
        CompilerResult forked = compile(tempDirectory, sourceDirectory, true, "-Xlint:-options,rawtypes");

        assertTrue(inProcess.isSuccess());
        assertTrue(forked.isSuccess());

        CompilerMessage inProcessMessage = onlyWarning(inProcess);
        CompilerMessage forkedMessage = onlyWarning(forked);
        assertTrue(
                forkedMessage.getMessage().startsWith("[rawtypes]"),
                "forked message lost its lint category: " + forkedMessage.getMessage());
        assertTrue(
                inProcessMessage.getMessage().startsWith("[rawtypes]"),
                "in-process message lost its lint category: " + inProcessMessage.getMessage());
        assertEquals(inProcessMessage.getStartLine(), forkedMessage.getStartLine());
        // the bodies still differ - javac's own output abbreviates the type to List where the API spells out
        // java.util.List - which is a separate parity gap, so only the category is compared here
    }

    /**
     * javac reports a module that {@code exports ... to} cannot find only as a {@code [module]} lint warning. Both
     * back-ends must surface it, and they report different columns: javac's own output (parsed when
     * {@code forceJavacCompilerUse} is set) points at the module name, the diagnostic API at the end of the name.
     */
    @ParameterizedTest(name = "forceJavacCompilerUse={0} -> column {1}")
    @CsvSource({"true, 25", "false, 32"})
    void testMissingModuleIsReportedAsWarning(
            boolean forceJavacCompilerUse, int expectedColumn, @TempDir Path tempDirectory) throws Exception {
        Path sourceDirectory = tempDirectory.resolve("src");
        Path moduleInfo = sourceDirectory.resolve("module-info.java");
        Files.createDirectories(sourceDirectory.resolve("com/company"));
        Files.write(moduleInfo, Arrays.asList("module testcase {", "\texports com.company to someOtherModule;", "}"));
        Files.write(
                sourceDirectory.resolve("com/company/SomeClass.java"),
                Arrays.asList("package com.company;", "", "public class SomeClass {", "}"));

        File buildDirectory = tempDirectory.resolve("build").toFile();
        Files.createDirectories(buildDirectory.toPath());
        CompilerConfiguration configuration = new CompilerConfiguration();
        configuration.setForceJavacCompilerUse(forceJavacCompilerUse);
        configuration.setWorkingDirectory(tempDirectory.toFile());
        configuration.setBuildDirectory(buildDirectory);
        configuration.setOutputLocation(new File(buildDirectory, "classes").getAbsolutePath());
        configuration.addSourceLocation(sourceDirectory.toString());
        configuration.setSourceVersion("11");
        configuration.setTargetVersion("11");
        configuration.setShowWarnings(true);

        CompilerResult result = getCompiler().performCompile(configuration);

        assertTrue(result.isSuccess(), "compilation failed: " + result.getCompilerMessages());
        // javac also warns about the missing system modules path; the module warning is the one of interest
        List<CompilerMessage> moduleWarnings = result.getCompilerMessages().stream()
                .filter(message -> message.getKind() == CompilerMessage.Kind.WARNING)
                .filter(message -> message.getMessage().contains("[module] module not found: someOtherModule"))
                .collect(Collectors.toList());
        assertEquals(1, moduleWarnings.size(), "expected the module warning in " + result.getCompilerMessages());
        CompilerMessage warning = moduleWarnings.get(0);
        assertEquals("module-info.java", getFileName(warning.getFile()));
        assertEquals(2, warning.getStartLine());
        assertEquals(expectedColumn, warning.getStartColumn());
    }

    private static CompilerMessage onlyWarning(CompilerResult result) {
        List<CompilerMessage> warnings = result.getCompilerMessages().stream()
                .filter(message -> message.getKind() == CompilerMessage.Kind.WARNING)
                .collect(Collectors.toList());
        assertEquals(1, warnings.size(), "expected exactly one warning, got " + result.getCompilerMessages());
        return warnings.get(0);
    }

    // ---- forked javac: executable lookup, version detection and command line ----

    private static final String SOURCE_LINE = "class Test {}";

    private static Path javaHomeJavac() {
        String name = System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win") ? "javac.exe" : "javac";
        return Paths.get(System.getProperty("java.home"), "bin", name);
    }

    private static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
    }

    /**
     * Writes a shell script that stands in for javac: {@code -version} prints {@code versionOutput} to the given
     * stream, anything else records its arguments, working directory and argument file and exits with
     * {@code exitCode}.
     */
    private static Path fakeJavac(Path dir, String versionOutput, boolean versionOnStderr, int exitCode)
            throws Exception {
        Assumptions.assumeFalse(isWindows(), "needs a POSIX shell");
        Path script = dir.resolve("fake-javac");
        String redirect = versionOnStderr ? " >&2" : "";
        Files.write(
                script,
                Arrays.asList(
                        "#!/bin/sh",
                        "if [ \"$1\" = \"-version\" ]; then echo \"" + versionOutput + "\"" + redirect + "; exit 0; fi",
                        "echo \"$@\" > \"" + dir + "/args.txt\"",
                        "pwd -P > \"" + dir + "/cwd.txt\"",
                        "for a in \"$@\"; do case \"$a\" in @*) cat \"${a#@}\" > \"" + dir
                                + "/argfile.txt\";; esac; done",
                        "echo 'Test.java:1: error: boom'",
                        "exit " + exitCode),
                StandardCharsets.UTF_8);
        assertTrue(script.toFile().setExecutable(true));
        return script;
    }

    private CompilerConfiguration forkConfiguration(Path tempDirectory, String executable) throws Exception {
        Path sourceDirectory = tempDirectory.resolve("src");
        Files.createDirectories(sourceDirectory);
        Files.write(sourceDirectory.resolve("Test.java"), Arrays.asList(SOURCE_LINE), StandardCharsets.UTF_8);
        File buildDirectory = tempDirectory.resolve("build").toFile();
        Files.createDirectories(buildDirectory.toPath());

        CompilerConfiguration configuration = new CompilerConfiguration();
        configuration.setFork(true);
        configuration.setExecutable(executable);
        configuration.setWorkingDirectory(tempDirectory.toFile());
        configuration.setBuildDirectory(buildDirectory);
        configuration.setOutputLocation(new File(buildDirectory, "classes").getAbsolutePath());
        configuration.addSourceLocation(sourceDirectory.toString());
        configuration.setSourceVersion("8");
        configuration.setTargetVersion("8");
        return configuration;
    }

    @Test
    void forkedCompilationWithExplicitExecutable(@TempDir Path tempDirectory) throws Exception {
        Path javac = javaHomeJavac();
        Assumptions.assumeTrue(Files.isRegularFile(javac), "no javac under java.home");
        CompilerConfiguration configuration = forkConfiguration(tempDirectory, javac.toString());
        configuration.addCompilerCustomArgument("-Xlint:-options", null);

        CompilerResult result = getCompiler().performCompile(configuration);

        assertTrue(result.isSuccess(), "forked javac failed: " + result.getCompilerMessages());
        assertTrue(Files.isRegularFile(tempDirectory.resolve("build/classes/Test.class")));
    }

    @Test
    void forkedCompilationReportsErrors(@TempDir Path tempDirectory) throws Exception {
        Path javac = javaHomeJavac();
        Assumptions.assumeTrue(Files.isRegularFile(javac), "no javac under java.home");
        CompilerConfiguration configuration = forkConfiguration(tempDirectory, javac.toString());
        Files.write(
                tempDirectory.resolve("src/Test.java"),
                Arrays.asList("class Test {", "  int x = \"s\";", "}"),
                StandardCharsets.UTF_8);
        configuration.addCompilerCustomArgument("-Xlint:-options", null);

        CompilerResult result = getCompiler().performCompile(configuration);

        assertFalse(result.isSuccess());
        assertEquals(1, result.getCompilerMessages().size());
        CompilerMessage message = result.getCompilerMessages().get(0);
        assertTrue(message.isError());
        assertEquals("Test.java", getFileName(message.getFile()));
        assertEquals(2, message.getStartLine());
    }

    @Test
    void getJavacExecutableUsesConfiguredExecutable() {
        CompilerConfiguration configuration = new CompilerConfiguration();
        configuration.setExecutable("/some/where/javac");

        assertEquals("/some/where/javac", new JavacCompiler().getJavacExecutable(configuration));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void getJavacExecutableAutodetects(String configured) {
        CompilerConfiguration configuration = new CompilerConfiguration();
        configuration.setExecutable(configured);

        String executable = new JavacCompiler().getJavacExecutable(configuration);

        assertNotNull(executable);
        assertTrue(
                new File(executable).isFile() || "javac".equals(executable),
                "autodetected executable is neither a file nor the PATH fallback: " + executable);
    }

    @Test
    void forkWithMissingExecutableFails(@TempDir Path tempDirectory) throws Exception {
        CompilerConfiguration configuration = forkConfiguration(
                tempDirectory, tempDirectory.resolve("no-such-javac").toString());

        CompilerException exception =
                assertThrows(CompilerException.class, () -> getCompiler().performCompile(configuration));

        // On Windows the command runs through cmd.exe, which starts and then exits non-zero, so the
        // failure is reported as an exit code rather than as an exception from launching the process.
        String message = exception.getMessage();
        assertTrue(
                message.startsWith("Error while executing the external compiler ")
                        || message.startsWith("Could not retrieve version from "),
                message);
        assertTrue(message.contains("no-such-javac"), message);
    }

    @Test
    void forkWithFailingVersionCommandFails(@TempDir Path tempDirectory) throws Exception {
        Path script = fakeJavac(tempDirectory, "unused", true, 0);
        Files.write(
                script,
                Arrays.asList("#!/bin/sh", "echo out-text", "echo err-text >&2", "exit 3"),
                StandardCharsets.UTF_8);
        CompilerConfiguration configuration = forkConfiguration(tempDirectory, script.toString());

        CompilerException exception =
                assertThrows(CompilerException.class, () -> getCompiler().performCompile(configuration));

        assertTrue(
                exception.getMessage().contains("Could not retrieve version from " + script), exception.getMessage());
        assertTrue(exception.getMessage().contains("Exit code 3"), exception.getMessage());
        assertTrue(exception.getMessage().contains("Output: out-text"), exception.getMessage());
        assertTrue(exception.getMessage().contains("Error: err-text"), exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"not a javac banner", "javac 1.", "javac unknown"})
    void forkWithUnparseableVersionOutputFails(String banner, @TempDir Path tempDirectory) throws Exception {
        Path script = fakeJavac(tempDirectory, banner, false, 0);
        CompilerConfiguration configuration = forkConfiguration(tempDirectory, script.toString());

        CompilerException e =
                assertThrows(CompilerException.class, () -> getCompiler().createCommandLine(configuration));
        assertTrue(
                e.getMessage().startsWith("Could not parse the javac version from the output of '" + script),
                e.getMessage());
        assertTrue(e.getMessage().contains(banner), e.getMessage());
    }

    @ParameterizedTest(name = "banner \"{0}\" on stderr={1}")
    @CsvSource({
        "javac 9, true",
        "javac 17.0.1, true",
        "javac 17.0.1, false",
        "javac 1.8.0_432, true",
        "javac 1.8.0_432, false"
    })
    void createCommandLineDependsOnForkedJavacVersion(String banner, boolean onStderr, @TempDir Path tempDirectory)
            throws Exception {
        Path script = fakeJavac(tempDirectory, banner, onStderr, 0);
        CompilerConfiguration configuration = forkConfiguration(tempDirectory, script.toString());
        configuration.setReleaseVersion("11");

        List<String> args = Arrays.asList(getCompiler().createCommandLine(configuration));

        if (banner.contains("1.8")) {
            assertFalse(args.contains("--release"), args.toString());
            assertTrue(args.contains("-source"), args.toString());
        } else {
            assertTrue(args.contains("--release"), args.toString());
            assertFalse(args.contains("-source"), args.toString());
        }
        assertTrue(args.contains(tempDirectory.resolve("src/Test.java").toString()), args.toString());
    }

    @Test
    void forkedCommandLineCarriesMemoryAndJvmArguments(@TempDir Path tempDirectory) throws Exception {
        Path script = fakeJavac(tempDirectory, "javac 17.0.1", true, 0);
        CompilerConfiguration configuration = forkConfiguration(tempDirectory, script.toString());
        configuration.setMaxmem("64m");
        configuration.setMeminitial("16m");
        configuration.addCompilerCustomArgument("-J-Dfoo=bar", null);
        configuration.addCompilerCustomArgument("-Xlint:none", null);

        CompilerResult result = getCompiler().performCompile(configuration);

        assertTrue(result.isSuccess(), result.getCompilerMessages().toString());
        String[] launched = new String(Files.readAllBytes(tempDirectory.resolve("args.txt")), StandardCharsets.UTF_8)
                .trim()
                .split(" ");
        assertTrue(launched[0].startsWith("@"), Arrays.toString(launched));
        assertEquals(
                Arrays.asList("-J-Xmx64m", "-J-Xms16m", "-J-Dfoo=bar"),
                Arrays.asList(launched).subList(1, launched.length));
        String argFile = new String(Files.readAllBytes(tempDirectory.resolve("argfile.txt")), StandardCharsets.UTF_8);
        assertTrue(argFile.contains("\"-Xlint:none\""), argFile);
        assertFalse(argFile.contains("-Xmx"), argFile);
    }

    @Test
    void forkedCommandLineOmitsEmptyMemorySettings(@TempDir Path tempDirectory) throws Exception {
        Path script = fakeJavac(tempDirectory, "javac 17.0.1", true, 0);
        CompilerConfiguration configuration = forkConfiguration(tempDirectory, script.toString());
        configuration.setMaxmem("");
        configuration.setMeminitial("");

        getCompiler().performCompile(configuration);

        String[] launched = new String(Files.readAllBytes(tempDirectory.resolve("args.txt")), StandardCharsets.UTF_8)
                .trim()
                .split(" ");
        assertEquals(1, launched.length, Arrays.toString(launched));
    }

    @Test
    void forkedJavacRunsInWorkingDirectoryAndExitCodeDecidesSuccess(@TempDir Path tempDirectory) throws Exception {
        Path script = fakeJavac(tempDirectory, "javac 17.0.1", true, 1);
        CompilerConfiguration configuration = forkConfiguration(tempDirectory, script.toString());
        Path workingDirectory = Files.createDirectories(tempDirectory.resolve("work"));
        configuration.setWorkingDirectory(workingDirectory.toFile());

        CompilerResult result = getCompiler().performCompile(configuration);

        assertFalse(result.isSuccess());
        assertEquals(1, result.getCompilerMessages().size());
        assertEquals(
                workingDirectory.toRealPath().toString(),
                new String(Files.readAllBytes(tempDirectory.resolve("cwd.txt")), StandardCharsets.UTF_8).trim());
    }

    /** A compiler whose log has debug enabled, so the forked command line is written to a script file. */
    private static JavacCompiler debugLoggingCompiler() {
        return new JavacCompiler() {
            @Override
            protected Logger getLog() {
                return (Logger) Proxy.newProxyInstance(
                        Logger.class.getClassLoader(), new Class<?>[] {Logger.class}, (proxy, method, args) -> {
                            if (method.getReturnType() == boolean.class) {
                                return "isDebugEnabled".equals(method.getName());
                            }
                            return null;
                        });
            }
        };
    }

    @Test
    void forkedDebugLoggingWritesCommandLineScript(@TempDir Path tempDirectory) throws Exception {
        Path script = fakeJavac(tempDirectory, "javac 17.0.1", true, 0);
        CompilerConfiguration configuration = forkConfiguration(tempDirectory, script.toString());

        debugLoggingCompiler().performCompile(configuration);

        Path debugScript = tempDirectory.resolve("build/javac.sh");
        assertTrue(Files.isRegularFile(debugScript));
        assertTrue(new String(Files.readAllBytes(debugScript), StandardCharsets.UTF_8).contains(script.toString()));
    }

    @Test
    void forkedDebugFileNameIsConfigurable(@TempDir Path tempDirectory) throws Exception {
        Path script = fakeJavac(tempDirectory, "javac 17.0.1", true, 0);
        CompilerConfiguration configuration = forkConfiguration(tempDirectory, script.toString());
        configuration.setDebugFileName("custom");

        debugLoggingCompiler().performCompile(configuration);

        assertTrue(Files.isRegularFile(tempDirectory.resolve("build/custom.sh")));
        assertFalse(Files.exists(tempDirectory.resolve("build/javac.sh")));
    }

    @Test
    void forkedArgumentFileCannotBeCreatedInMissingBuildDirectory(@TempDir Path tempDirectory) throws Exception {
        CompilerConfiguration configuration = forkConfiguration(tempDirectory, "unused");
        configuration.setBuildDirectory(tempDirectory.resolve("missing").toFile());

        CompilerException exception = assertThrows(
                CompilerException.class,
                () -> debugLoggingCompiler().compileOutOfProcess(configuration, "unused", new String[0]));

        assertEquals("Error creating file with javac arguments", exception.getMessage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("lintCategoryArguments")
    void lintCategoryOf(String description, String rendered, String message, String expected) {
        assertEquals(expected, JavaxToolsCompiler.lintCategoryOf(new StubDiagnostic(rendered), message));
    }

    private static Stream<Arguments> lintCategoryArguments() {
        return Stream.of(
                Arguments.of(
                        "English warning",
                        "/src/Raw.java:2: warning: [rawtypes] found raw type: java.util.List",
                        "found raw type: java.util.List",
                        "[rawtypes]"),
                Arguments.of(
                        "localised marker",
                        "./src/Main.java:9: \u8b66\u544a:[deprecation] java.io.File \u306e toURL()",
                        "java.io.File \u306e toURL()",
                        "[deprecation]"),
                Arguments.of(
                        "wrapped message",
                        "/src/Raw.java:2: warning: [rawtypes] found raw type: java.util.List\n"
                                + " java.util.List raw() {\n"
                                + " ^\n"
                                + "  missing type arguments for generic class java.util.List<E>",
                        "found raw type: java.util.List\n  missing type arguments for generic class java.util.List<E>",
                        "[rawtypes]"),
                Arguments.of("no category", "/src/Test.java:3: error: not a statement", "not a statement", null),
                Arguments.of(
                        "brackets in path",
                        "/src/build[1]/Test.java:3: error: not a statement",
                        "not a statement",
                        null),
                Arguments.of("message absent from rendering", "something else entirely", "not a statement", null),
                Arguments.of("no message", "/src/Test.java:3: warning: [module] gone", "", null));
    }

    @Test
    void lintCategoryOfUnrenderableDiagnostic() {
        assertNull(JavaxToolsCompiler.lintCategoryOf(
                new StubDiagnostic(null) {
                    @Override
                    public String toString() {
                        throw new IllegalStateException("JDK-8210649");
                    }
                },
                "found raw type: java.util.List"));
    }

    /**
     * A diagnostic whose only meaningful part is its rendering, which is all {@code lintCategoryOf} reads.
     */
    private static class StubDiagnostic implements Diagnostic<JavaFileObject> {
        private final String rendered;

        StubDiagnostic(String rendered) {
            this.rendered = rendered;
        }

        @Override
        public String toString() {
            return rendered;
        }

        @Override
        public Kind getKind() {
            return Kind.WARNING;
        }

        @Override
        public JavaFileObject getSource() {
            return null;
        }

        @Override
        public long getPosition() {
            return NOPOS;
        }

        @Override
        public long getStartPosition() {
            return NOPOS;
        }

        @Override
        public long getEndPosition() {
            return NOPOS;
        }

        @Override
        public long getLineNumber() {
            return NOPOS;
        }

        @Override
        public long getColumnNumber() {
            return NOPOS;
        }

        @Override
        public String getCode() {
            return null;
        }

        @Override
        public String getMessage(Locale locale) {
            return null;
        }
    }
}
