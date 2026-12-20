package org.codehaus.plexus.compiler.ajc;

import org.aspectj.org.eclipse.jdt.internal.compiler.classfmt.ClassFileConstants;
import org.codehaus.plexus.compiler.CompilerException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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

    @Test
    void unknownVersionIsRejected() {
        CompilerException e =
                assertThrows(CompilerException.class, () -> AspectJCompiler.versionStringToMajorMinor("28"));
        assertEquals("Unknown Java source/target version number: 28", e.getMessage());
    }
}
