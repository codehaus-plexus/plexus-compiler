package org.codehaus.plexus.compiler.eclipse;

import java.util.Arrays;
import java.util.Collection;

import org.codehaus.plexus.compiler.AbstractCompilerTest;
import org.codehaus.plexus.compiler.CompilerConfiguration;
import org.junit.jupiter.api.BeforeEach;

public class EclipseCompilerErrorsAsWarningsTest extends AbstractCompilerTest {

    @Override
    protected void configureCompilerConfig(CompilerConfiguration compilerConfig) {
        compilerConfig.addCompilerCustomArgument("-errorsAsWarnings", "true");
    }

    @BeforeEach
    public void setUp() throws Exception {
        setCompilerDebug(true);
        setCompilerDeprecationWarnings(true);
    }

    @Override
    protected String getRoleHint() {
        return "eclipse";
    }

    @Override
    protected int expectedErrors() {
        return 0;
    }

    @Override
    protected int expectedWarnings() {
        return 6;
    }

    @Override
    protected Collection<String> expectedOutputFiles() {
        // assert is a keyword since Java 1.4, so ReservedWord does not compile on a modern source level
        if (getJavaFeatureVersion() >= 9) {
            return Arrays.asList(
                    "org/codehaus/foo/Deprecation.class",
                    "org/codehaus/foo/ExternalDeps.class",
                    "org/codehaus/foo/Person.class");
        }
        return Arrays.asList(
                "org/codehaus/foo/Deprecation.class",
                "org/codehaus/foo/ExternalDeps.class",
                "org/codehaus/foo/Person.class",
                "org/codehaus/foo/ReservedWord.class");
    }
}
