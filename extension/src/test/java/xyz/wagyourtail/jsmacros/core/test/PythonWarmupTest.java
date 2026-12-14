// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.core.test;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import xyz.wagyourtail.jsmacros.core.Core;
import xyz.wagyourtail.jsmacros.graal.GraalExtension;
import xyz.wagyourtail.jsmacros.graal.js.JsExtension;
import xyz.wagyourtail.jsmacros.graal.language.impl.GraalLanguageDefinition;
import xyz.wagyourtail.jsmacros.test.stubs.EventRegistryStub;
import xyz.wagyourtail.jsmacros.test.stubs.ProfileStub;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class PythonWarmupTest {
    @TempDir
    Path directory;

    @Test
    void providerWarmsPythonOnADaemonWithoutBlockingInitialization() throws Exception {
        assertTrue(GraalLanguageDefinition.engine.getLanguages().containsKey("python"));
        var core = new Core<>(EventRegistryStub::new, ProfileStub::new, directory.resolve("config").toFile(),
                directory.resolve("macros").toFile(), LoggerFactory.getLogger("test"));
        var graal = new GraalExtension();
        var warmupThread = new CompletableFuture<Thread>();
        var release = new CompletableFuture<Void>();
        var finished = graal.getPythonWarmup().thenRun(() -> {
            warmupThread.complete(Thread.currentThread());
            release.join();
        });
        try {
            CompletableFuture.runAsync(() -> core.extensions.loadExtensions(() -> List.of(graal, new JsExtension())))
                    .get(10, TimeUnit.SECONDS);
            Thread thread = warmupThread.get(60, TimeUnit.SECONDS);
            assertTrue(thread.isDaemon());
            assertNotSame(Thread.currentThread(), thread);
            assertTrue(thread.isAlive());
            assertFalse(core.extensions.notLoaded());
        } finally {
            release.complete(null);
        }
        finished.toCompletableFuture().get(5, TimeUnit.SECONDS);
    }
}
