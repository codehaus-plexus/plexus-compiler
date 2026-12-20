package org.codehaus.plexus.compiler.eclipse;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;

import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Holds a compilation in its first annotation processing round until the test releases it, so that a second
 * compilation can run on the same compiler instance in between.
 */
@SupportedAnnotationTypes("*")
public class BlockingProcessor extends AbstractProcessor {
    private static CountDownLatch entered;
    private static CountDownLatch released;

    static void reset() {
        entered = new CountDownLatch(1);
        released = new CountDownLatch(1);
    }

    static boolean awaitEntered() throws InterruptedException {
        return entered.await(30, TimeUnit.SECONDS);
    }

    static void release() {
        released.countDown();
    }

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        if (entered.getCount() > 0) {
            entered.countDown();
            try {
                released.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        return false;
    }
}
