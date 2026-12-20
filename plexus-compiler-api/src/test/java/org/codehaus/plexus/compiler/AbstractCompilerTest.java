package org.codehaus.plexus.compiler;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbstractCompilerTest {

    @Test
    void getSourceFilesForSourceRootShouldReturnEmptyForNotExistingLocation() {

        CompilerConfiguration config = new CompilerConfiguration();
        File fileLocation = new File("non/existing/location").getAbsoluteFile();

        assertFalse(fileLocation.exists());

        Set<String> sourcesFile = AbstractCompiler.getSourceFilesForSourceRoot(config, fileLocation.getAbsolutePath());

        assertTrue(sourcesFile.isEmpty());
    }

    private static class TestCompiler extends AbstractCompiler {
        TestCompiler(CompilerOutputStyle style) {
            super(style, ".java", ".class", "out.jar");
        }

        @Override
        public String getCompilerId() {
            return "test";
        }

        @Override
        public String[] createCommandLine(CompilerConfiguration config) {
            return new String[0];
        }

        static String className(String fileName, String sourceDir) throws CompilerException {
            return makeClassName(fileName, sourceDir);
        }

        void replaceLogger(Logger logger) throws ReflectiveOperationException {
            Field field = AbstractCompiler.class.getDeclaredField("log");
            field.setAccessible(true);
            field.set(this, logger);
        }

        void log(String[] sourceFiles, CompilerConfiguration config) {
            logCompiling(sourceFiles, config);
        }
    }

    private static String path(String... elements) {
        StringBuilder sb = new StringBuilder();
        for (String element : elements) {
            if (sb.length() > 0) {
                sb.append(File.separator);
            }
            sb.append(element);
        }
        return sb.toString();
    }

    private static Path touch(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[0]);
        return file;
    }

    @Test
    void makeClassNameShouldDeriveNameOfExistingFileUnderSourceDir(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectory(tmp.resolve("src"));
        Path file = touch(src.resolve(path("org", "foo", "Bar.java")));

        assertEquals("org.foo.Bar", TestCompiler.className(file.toString(), src.toString()));
    }

    @Test
    void makeClassNameShouldIgnoreTrailingSeparatorOfSourceDir(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectory(tmp.resolve("src"));
        Path file = touch(src.resolve(path("org", "Bar.java")));

        assertEquals("org.Bar", TestCompiler.className(file.toString(), src + File.separator));
    }

    @Test
    void makeClassNameShouldResolveRelativeFileNameAgainstSourceDir(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectory(tmp.resolve("src"));
        touch(src.resolve(path("org", "Bar.java")));

        assertEquals("org.Bar", TestCompiler.className(path("org", "Bar.java"), src.toString()));
    }

    @Test
    void makeClassNameShouldCanonicalizeRelativeFileNameFoundInSourceDir(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectory(tmp.resolve("src"));
        touch(src.resolve(path("org", "Bar.java")));

        assertEquals("org.Bar", TestCompiler.className(path(".", "org", "Bar.java"), src.toString()));
    }

    @Test
    void makeClassNameShouldFallBackToNameConversionForFileOutsideSourceDir(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectory(tmp.resolve("src"));
        Path outside = touch(tmp.resolve(path("other", "Baz.java")));

        // the absolute path is converted as is, so the leading separator becomes a leading dot
        String expected = outside.toString()
                .substring(0, outside.toString().length() - 5)
                .replace('\\', '.')
                .replace('/', '.');
        assertEquals(expected, TestCompiler.className(outside.toString(), src.toString()));
        assertTrue(expected.endsWith(".other.Baz"));
    }

    @Test
    void makeClassNameShouldConvertNonExistingFileWithoutSourceDir() throws Exception {
        assertEquals("org.foo.Bar", TestCompiler.className(path("org", "foo", "Bar.java"), null));
        assertEquals("org.foo.Bar", TestCompiler.className("org/foo/Bar.java", null));
        assertEquals("org.foo.Bar", TestCompiler.className("org\\foo\\Bar.java", null));
    }

    @Test
    void makeClassNameShouldKeepSuffixOfNonJavaFileThatDoesNotExist() throws Exception {
        assertEquals("org.foo.Bar.txt", TestCompiler.className("org/foo/Bar.txt", null));
        assertEquals("org.foo.Bar", TestCompiler.className("org/foo/Bar", null));
    }

    @Test
    void makeClassNameCutsFiveCharactersWhateverTheSuffixIs(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectory(tmp.resolve("src"));
        Path file = touch(src.resolve(path("org", "Bar.txt")));

        // current behaviour (bug): the last five characters are cut whatever they are, "Bar.txt" loses "r.txt"
        assertEquals("org.Ba", TestCompiler.className(file.toString(), src.toString()));
    }

    @Test
    void makeClassNameTreatsSiblingDirectoryWithSourceDirPrefixAsInside(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectory(tmp.resolve("src"));
        Path sibling = touch(tmp.resolve(path("src2", "org", "Bar.java")));

        // current behaviour (bug): "src2" starts with "src", so the sibling directory counts as being under
        // the source dir, one character of its name is cut instead of the separator and a leading dot remains
        assertEquals(".org.Bar", TestCompiler.className(sibling.toString(), src.toString()));
    }

    @Test
    void makeClassNameShouldFallBackWhenNeitherFileNorSourceDirMatch(@TempDir Path tmp) throws Exception {
        Path src = Files.createDirectory(tmp.resolve("src"));

        assertEquals("org.Missing", TestCompiler.className(path("org", "Missing.java"), src.toString()));
    }

    @Test
    void makeClassNameShouldFailWhenCanonicalPathCannotBeComputed() {
        CompilerException e =
                assertThrows(CompilerException.class, () -> TestCompiler.className("Foo.java", "bad\0dir"));

        assertTrue(e.getMessage().startsWith("Error while getting the canonical path of '"), e.getMessage());
        assertTrue(e.getMessage().endsWith("'."), e.getMessage());
        assertTrue(e.getCause() instanceof IOException);
    }

    @Test
    void getOutputFileEndingShouldReturnConfiguredEndingForOneOutputFilePerInputFile() throws Exception {
        TestCompiler compiler = new TestCompiler(CompilerOutputStyle.ONE_OUTPUT_FILE_PER_INPUT_FILE);

        assertEquals(".class", compiler.getOutputFileEnding(new CompilerConfiguration()));
    }

    @Test
    void getOutputFileEndingShouldRejectOneOutputFileForAllInputFiles() {
        TestCompiler compiler = new TestCompiler(CompilerOutputStyle.ONE_OUTPUT_FILE_FOR_ALL_INPUT_FILES);

        RuntimeException e =
                assertThrows(RuntimeException.class, () -> compiler.getOutputFileEnding(new CompilerConfiguration()));

        assertEquals("This compiler implementation doesn't have one output file per input file.", e.getMessage());
    }

    @Test
    void getOutputFileShouldReturnConfiguredFileForOneOutputFileForAllInputFiles() throws Exception {
        TestCompiler compiler = new TestCompiler(CompilerOutputStyle.ONE_OUTPUT_FILE_FOR_ALL_INPUT_FILES);

        assertEquals("out.jar", compiler.getOutputFile(new CompilerConfiguration()));
    }

    @Test
    void getOutputFileShouldRejectOneOutputFilePerInputFile() {
        TestCompiler compiler = new TestCompiler(CompilerOutputStyle.ONE_OUTPUT_FILE_PER_INPUT_FILE);

        RuntimeException e =
                assertThrows(RuntimeException.class, () -> compiler.getOutputFile(new CompilerConfiguration()));

        assertEquals("This compiler implementation doesn't have one output file for all files.", e.getMessage());
    }

    /** Records the formatted message of every info call; the other Logger methods answer defaults. */
    private static Logger recordingLogger(List<String> infos, boolean infoEnabled) {
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getName().equals("isInfoEnabled")) {
                return infoEnabled;
            }
            if (method.getName().equals("info") && args != null && args.length == 1) {
                infos.add((String) args[0]);
            }
            Class<?> type = method.getReturnType();
            return type == boolean.class ? Boolean.FALSE : null;
        };
        return (Logger) Proxy.newProxyInstance(
                AbstractCompilerTest.class.getClassLoader(), new Class<?>[] {Logger.class}, handler);
    }

    private static List<String> logCompiling(String[] sourceFiles, CompilerConfiguration config) throws Exception {
        TestCompiler compiler = new TestCompiler(CompilerOutputStyle.ONE_OUTPUT_FILE_PER_INPUT_FILE);
        List<String> infos = new ArrayList<>();
        compiler.replaceLogger(recordingLogger(infos, true));
        compiler.log(sourceFiles, config);
        return infos;
    }

    @Test
    void logCompilingShouldReportOutputLocationWithoutWorkingDirectory() throws Exception {
        CompilerConfiguration config = new CompilerConfiguration();
        config.setOutputLocation("target/classes");

        List<String> infos = logCompiling(new String[] {"A.java", "B.java"}, config);

        assertEquals(1, infos.size());
        assertEquals("Compiling 2 source files with test [" + config.describe() + "] to target/classes", infos.get(0));
    }

    @Test
    void logCompilingShouldUseSingularForOneSourceFileAndOmitCountForNull() throws Exception {
        CompilerConfiguration config = new CompilerConfiguration();
        config.setOutputLocation("out");

        assertEquals(
                "Compiling 1 source file with test [" + config.describe() + "] to out",
                logCompiling(new String[] {"A.java"}, config).get(0));
        assertEquals(
                "Compiling with test [" + config.describe() + "] to out",
                logCompiling(null, config).get(0));
    }

    @Test
    void logCompilingShouldReportOutputLocationRelativeToWorkingDirectory(@TempDir Path tmp) throws Exception {
        CompilerConfiguration config = new CompilerConfiguration();
        config.setWorkingDirectory(tmp.toFile());
        config.setOutputLocation(tmp.resolve(path("target", "classes")).toString());

        List<String> infos = logCompiling(new String[0], config);

        assertEquals(
                "Compiling 0 source files with test [" + config.describe() + "] to " + path("target", "classes"),
                infos.get(0));
    }

    @Test
    void logCompilingShouldReportOutputLocationOutsideWorkingDirectoryRelatively(@TempDir Path tmp) throws Exception {
        Path work = Files.createDirectory(tmp.resolve("work"));
        CompilerConfiguration config = new CompilerConfiguration();
        config.setWorkingDirectory(work.toFile());
        config.setOutputLocation(tmp.resolve("classes").toString());

        List<String> infos = logCompiling(new String[0], config);

        assertTrue(infos.get(0).endsWith(" to " + path("..", "classes")), infos.get(0));
    }

    @Test
    void logCompilingShouldKeepOutputLocationWhenItCannotBeRelativized(@TempDir Path tmp) throws Exception {
        CompilerConfiguration config = new CompilerConfiguration();
        // an absolute working directory and a relative output location cannot be relativized
        config.setWorkingDirectory(tmp.toFile());
        config.setOutputLocation(path("target", "classes"));

        List<String> infos = logCompiling(new String[0], config);

        assertTrue(infos.get(0).endsWith(" to " + path("target", "classes")), infos.get(0));
    }

    @Test
    void logCompilingShouldLogNothingWhenInfoIsDisabled() throws Exception {
        TestCompiler compiler = new TestCompiler(CompilerOutputStyle.ONE_OUTPUT_FILE_PER_INPUT_FILE);
        List<String> infos = new ArrayList<>();
        compiler.replaceLogger(recordingLogger(infos, false));

        compiler.log(new String[0], new CompilerConfiguration());

        assertTrue(infos.isEmpty());
    }
}
