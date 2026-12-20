package org.codehaus.plexus.compiler.eclipse;

/**
 * The MIT License
 * <p>
 * Copyright (c) 2005, The Codehaus
 * <p>
 * Permission is hereby granted, free of charge, to any person obtaining a copy of
 * this software and associated documentation files (the "Software"), to deal in
 * the Software without restriction, including without limitation the rights to
 * use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies
 * of the Software, and to permit persons to whom the Software is furnished to do
 * so, subject to the following conditions:
 * <p>
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 * <p>
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @author <a href="mailto:trygvis@inamo.no">Trygve Laugst&oslash;l</a>
 * @deprecated Not used by plexus-compiler. It will be removed in the next major version.
 */
@Deprecated(since = "2.20.0")
public class SourceCodeLocator {
    private List<String> sourceRoots;

    private Map<String, File> cache;

    public SourceCodeLocator(List<String> sourceRoots) {
        this.sourceRoots = sourceRoots;

        cache = new HashMap<>();
    }

    public File findSourceCodeForClass(String className) {
        File f = cache.get(className);

        if (f != null) {
            return f;
        }

        String sourceName =
                className.replace('.', System.getProperty("file.separator").charAt(0));

        sourceName += ".java";

        f = findInRoots(sourceName);

        cache.put(className, f);

        return f;
    }

    private File findInRoots(String s) {
        for (String root : sourceRoots) {
            File f = new File(root, s);

            if (f.exists()) {
                return f;
            }
        }

        return null;
    }
}
