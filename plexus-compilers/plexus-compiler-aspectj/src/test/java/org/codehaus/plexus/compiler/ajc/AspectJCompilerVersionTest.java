package org.codehaus.plexus.compiler.ajc;

import java.nio.file.Files;
import java.nio.file.Path;

import org.aspectj.org.eclipse.jdt.internal.compiler.classfmt.ClassFileConstants;
import org.codehaus.plexus.compiler.CompilerConfiguration;
import org.codehaus.plexus.compiler.CompilerException;
import org.codehaus.plexus.compiler.CompilerResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AspectJCompilerVersionTest {

    @Test
    void defaultsAndJava8MapToJdk8() throws Exception {
        for (String version : new String[] {"", " ", "1.8", "8", "8.0"}) {
            assertEquals(ClassFileConstants.JDK1_8, AspectJCompiler.versionStringToMajorMinor(version), version);
        }
    }

    @Test
    void nullMapsToJdk8() throws Exception {
        assertEquals(ClassFileConstants.JDK1_8, AspectJCompiler.versionStringToMajorMinor(null));
    }

    @Test
    void java17To27MapToTheirLevels() throws Exception {
        assertEquals(ClassFileConstants.JDK17, AspectJCompiler.versionStringToMajorMinor("17"));
        assertEquals(ClassFileConstants.JDK21, AspectJCompiler.versionStringToMajorMinor("21.0"));
        assertEquals(ClassFileConstants.JDK22, AspectJCompiler.versionStringToMajorMinor("22"));
        assertEquals(ClassFileConstants.JDK25, AspectJCompiler.versionStringToMajorMinor("25"));
        assertEquals(ClassFileConstants.JDK27, AspectJCompiler.versionStringToMajorMinor("27"));
    }

    private CompilerResult compile(Path dir, String release, String source) throws Exception {
        Files.writeString(dir.resolve("Example.java"), source);
        CompilerConfiguration config = new CompilerConfiguration();
        config.addSourceLocation(dir.toString());
        config.setOutputLocation(dir.resolve("classes").toString());
        config.setReleaseVersion(release);
        config.addClasspathEntry(Path.of(org.aspectj.lang.JoinPoint.class
                        .getProtectionDomain()
                        .getCodeSource()
                        .getLocation()
                        .toURI())
                .toString());
        return new AspectJCompiler().performCompile(config);
    }

    @Test
    void compilesForJava27(@TempDir Path dir) throws Exception {
        CompilerResult result = compile(dir, "27", "public class Example {}");
        assertTrue(result.isSuccess(), () -> result.getCompilerMessages().toString());
        try (java.io.DataInputStream in =
                new java.io.DataInputStream(Files.newInputStream(dir.resolve("classes/Example.class")))) {
            assertEquals(0xCAFEBABE, in.readInt());
            in.readUnsignedShort();
            assertEquals(71, in.readUnsignedShort());
        }
    }

    @Test
    void rejectsUnsupportedJava7(@TempDir Path dir) {
        CompilerException error =
                assertThrows(CompilerException.class, () -> compile(dir, "1.7", "public class Example {}"));
        assertTrue(error.getMessage().contains("Java 8"), error.getMessage());
    }

    @Test
    void reportsCompilationFailure(@TempDir Path dir) throws Exception {
        CompilerResult result = compile(dir, "8", "public class Example { int value = ; }");
        assertFalse(result.isSuccess());
        assertTrue(result.getCompilerMessages().stream().anyMatch(message -> message.isError()));
    }

    @Test
    void unknownVersionIsRejected() {
        CompilerException e =
                assertThrows(CompilerException.class, () -> AspectJCompiler.versionStringToMajorMinor("28"));
        assertEquals("Unknown Java source/target version number: 28", e.getMessage());
    }
}
