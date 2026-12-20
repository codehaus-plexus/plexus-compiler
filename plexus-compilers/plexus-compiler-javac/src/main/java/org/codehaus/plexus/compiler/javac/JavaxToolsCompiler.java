package org.codehaus.plexus.compiler.javac;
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

import javax.inject.Named;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

import org.codehaus.plexus.compiler.CompilerConfiguration;
import org.codehaus.plexus.compiler.CompilerException;
import org.codehaus.plexus.compiler.CompilerMessage;
import org.codehaus.plexus.compiler.CompilerResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Olivier Lamy
 * @author <a href="mailto:david.lloyd@redhat.com">David M. Lloyd</a>
 * @since 2.0
 */
@Named
public class JavaxToolsCompiler implements InProcessCompiler {
    private final Logger log = LoggerFactory.getLogger(getClass());
    /**
     * is that thread safe ???
     */
    @SuppressWarnings("restriction")
    private final JavaCompiler COMPILER = newJavaCompiler();

    protected JavaCompiler newJavaCompiler() {
        return ToolProvider.getSystemJavaCompiler();
    }

    private final List<JavaCompiler> JAVA_COMPILERS = new CopyOnWriteArrayList<>();

    private JavaCompiler getJavaCompiler(CompilerConfiguration compilerConfiguration) {
        switch (compilerConfiguration.getCompilerReuseStrategy()) {
            case AlwaysNew:
                return newJavaCompiler();
            case ReuseCreated:
                JavaCompiler javaCompiler;
                synchronized (JAVA_COMPILERS) {
                    if (!JAVA_COMPILERS.isEmpty()) {
                        javaCompiler = JAVA_COMPILERS.get(0);
                        JAVA_COMPILERS.remove(javaCompiler);
                        return javaCompiler;
                    }
                }
                javaCompiler = newJavaCompiler();
                return javaCompiler;
            case ReuseSame:
            default:
                return COMPILER;
        }
    }

    private void releaseJavaCompiler(JavaCompiler javaCompiler, CompilerConfiguration compilerConfiguration) {
        if (javaCompiler == null) {
            return;
        }
        if (compilerConfiguration.getCompilerReuseStrategy()
                == CompilerConfiguration.CompilerReuseStrategy.ReuseCreated) {
            JAVA_COMPILERS.add(javaCompiler);
        }
    }

    @Override
    public CompilerResult compileInProcess(String[] args, final CompilerConfiguration config, String[] sourceFiles)
            throws CompilerException {
        JavaCompiler compiler = getJavaCompiler(config);
        try {
            if (compiler == null) {
                CompilerMessage message = new CompilerMessage(
                        "No compiler is provided in this environment. "
                                + "Perhaps you are running on a JRE rather than a JDK?",
                        CompilerMessage.Kind.ERROR);
                return new CompilerResult(false, Collections.singletonList(message));
            }
            String sourceEncoding = config.getSourceEncoding();
            Charset sourceCharset = sourceEncoding == null ? null : Charset.forName(sourceEncoding);
            DiagnosticCollector<JavaFileObject> collector = new DiagnosticCollector<>();
            try (StandardJavaFileManager standardFileManager =
                    compiler.getStandardFileManager(collector, null, sourceCharset)) {

                Iterable<? extends JavaFileObject> fileObjects =
                        standardFileManager.getJavaFileObjectsFromStrings(Arrays.asList(sourceFiles));

                /*(Writer out,
                JavaFileManager fileManager,
                DiagnosticListener<? super JavaFileObject> diagnosticListener,
                Iterable<String> options,
                Iterable<String> classes,
                Iterable<? extends JavaFileObject> compilationUnits)*/

                List<String> arguments = Arrays.asList(args);

                JavaCompiler.CompilationTask task =
                        compiler.getTask(null, standardFileManager, collector, arguments, null, fileObjects);
                Boolean result = task.call();
                List<CompilerMessage> compilerMsgs = new ArrayList<>();

                for (Diagnostic<? extends JavaFileObject> diagnostic : collector.getDiagnostics()) {
                    CompilerMessage.Kind kind = convertKind(diagnostic);

                    String baseMessage;
                    try {
                        baseMessage = diagnostic.getMessage(Locale.getDefault());
                    } catch (Throwable e) // ignore any possible error from jdk
                    {
                        // workaround for https://bugs.openjdk.java.net/browse/JDK-8210649
                        // workaround for https://bugs.openjdk.java.net/browse/JDK-8216202
                        log.debug(
                                "Ignore Issue get JavaCompiler Diagnostic message (see https://bugs.openjdk.java.net/browse/JDK-8210649):"
                                        + e.getMessage(),
                                e);
                        // in this case we try to replace the baseMessage with toString (hoping this does not throw a
                        // new exception..
                        baseMessage = diagnostic.toString();
                    }
                    if (baseMessage == null) {
                        continue;
                    }
                    JavaFileObject source = diagnostic.getSource();
                    String longFileName = source == null ? null : source.toUri().getPath();
                    String shortFileName = source == null ? null : source.getName();
                    String formattedMessage = baseMessage;
                    int lineNumber = Math.max(0, (int) diagnostic.getLineNumber());
                    int columnNumber = Math.max(0, (int) diagnostic.getColumnNumber());
                    if (source != null && lineNumber > 0) {
                        // Some compilers like to copy the file name into the message, which makes it appear twice.
                        String possibleTrimming = longFileName + ":" + lineNumber + ": ";
                        if (formattedMessage.startsWith(possibleTrimming)) {
                            formattedMessage = formattedMessage.substring(possibleTrimming.length());
                        } else {
                            possibleTrimming = shortFileName + ":" + lineNumber + ": ";
                            if (formattedMessage.startsWith(possibleTrimming)) {
                                formattedMessage = formattedMessage.substring(possibleTrimming.length());
                            }
                        }
                    }
                    String lintCategory = lintCategoryOf(diagnostic, baseMessage);
                    if (lintCategory != null && !formattedMessage.startsWith(lintCategory)) {
                        formattedMessage = lintCategory + " " + formattedMessage;
                    }
                    compilerMsgs.add(new CompilerMessage(
                            longFileName, kind, lineNumber, columnNumber, lineNumber, columnNumber, formattedMessage));
                }
                if (!Boolean.TRUE.equals(result) && compilerMsgs.isEmpty()) {
                    compilerMsgs.add(
                            new CompilerMessage("An unknown compilation problem occurred", CompilerMessage.Kind.ERROR));
                }

                return new CompilerResult(result, compilerMsgs);
            }
        } catch (Exception e) {
            throw new CompilerException(e.getMessage(), e);
        } finally {
            releaseJavaCompiler(compiler, config);
        }
    }

    /**
     * Returns the bracketed {@code -Xlint} category javac prints in front of a message, for example
     * {@code [deprecation]}, or {@code null} when the message carries none.
     * <p>
     * {@link Diagnostic#getMessage(java.util.Locale)} leaves the category out, and the JDK considers that
     * intentional (<a href="https://bugs.openjdk.org/browse/JDK-8292634">JDK-8292634</a>), so it is read back
     * from {@link Diagnostic#toString()}. The forked compiler keeps the category because it parses javac's
     * own output, and without this the two back-ends disagree.
     * <p>
     * The category is located by anchoring on the message rather than on the {@code warning:} marker in front
     * of it, because that marker is localised while the category never is.
     */
    static String lintCategoryOf(Diagnostic<? extends JavaFileObject> diagnostic, String message) {
        if (message == null || message.isEmpty()) {
            return null;
        }
        String rendered;
        try {
            rendered = diagnostic.toString();
        } catch (Throwable e) {
            // same JDK-8210649 / JDK-8216202 exposure as getMessage() above
            return null;
        }
        if (rendered == null) {
            return null;
        }
        int newLine = message.indexOf('\n');
        // a wrapped message continues below the source line and caret, so only its first line is contiguous here
        String firstLine = newLine < 0 ? message : message.substring(0, newLine);
        int messageStart = rendered.indexOf(firstLine);
        if (messageStart <= 0) {
            return null;
        }
        String head = rendered.substring(0, messageStart);
        int close = head.lastIndexOf(']');
        if (close < 0 || !head.substring(close + 1).trim().isEmpty()) {
            return null;
        }
        int open = head.lastIndexOf('[', close);
        if (open < 0) {
            return null;
        }
        String category = head.substring(open + 1, close);
        if (category.isEmpty()) {
            return null;
        }
        // a lint category is a single token; anything else is a bracket that happens to sit in a path
        for (int i = 0; i < category.length(); i++) {
            char c = category.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '-' && c != '_') {
                return null;
            }
        }
        return head.substring(open, close + 1);
    }

    private CompilerMessage.Kind convertKind(Diagnostic<? extends JavaFileObject> diagnostic) {
        CompilerMessage.Kind kind;
        switch (diagnostic.getKind()) {
            case ERROR:
                kind = CompilerMessage.Kind.ERROR;
                break;
            case WARNING:
                kind = CompilerMessage.Kind.WARNING;
                break;
            case MANDATORY_WARNING:
                kind = CompilerMessage.Kind.MANDATORY_WARNING;
                break;
            case NOTE:
                kind = CompilerMessage.Kind.NOTE;
                break;
            default:
                kind = CompilerMessage.Kind.OTHER;
                break;
        }
        return kind;
    }
}
