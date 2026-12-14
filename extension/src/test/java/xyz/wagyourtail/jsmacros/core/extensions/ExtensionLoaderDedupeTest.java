// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.core.extensions;

import xyz.wagyourtail.jsmacros.core.Core;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExtensionLoaderDedupeTest {

    private static Extension stub(String name) {
        return new Extension() {
            @Override
            public String getExtensionName() {
                return name;
            }

            @Override
            public void init(Core<?, ?> runner) {
            }
        };
    }

    @Test
    void lookupDuringInitializationDoesNotRestartDiscovery() {
        var loader = new ExtensionLoader(null);
        var graal = stub("graal");
        var companion = new Extension() {
            int calls;

            @Override
            public String getExtensionName() {
                return "companion";
            }

            @Override
            public void init(Core<?, ?> runner) {
                calls++;
                assertSame(graal, loader.getExtensionForName("graal"));
            }
        };
        loader.loadExtensions(() -> List.of(graal, stub("graaljs"), companion));
        loader.loadExtensions();
        assertEquals(1, companion.calls);
    }

    @Test
    void failedCompanionDoesNotRestartOrBlockOtherProviders() {
        var loader = new ExtensionLoader(null);
        var graal = stub("graal");
        var broken = new Extension() {
            int calls;

            @Override
            public String getExtensionName() {
                return "broken";
            }

            @Override
            public void init(Core<?, ?> runner) {
                calls++;
                throw new IllegalStateException("Failed to start");
            }
        };
        var js = stub("graaljs");
        loader.loadExtensions(() -> List.of(broken, graal, js));
        assertSame(graal, loader.getExtensionForName("graal"));
        assertEquals(java.util.Set.of(graal, js), loader.getAllExtensions());
        assertEquals(1, broken.calls);
    }

    @Test
    void missingRequiredProvidersFailWithoutRetryingDiscovery() {
        for (String missing : List.of("graal", "graaljs")) {
            var loader = new ExtensionLoader(null);
            int[] discoveries = {0};
            var failure = assertThrows(IllegalStateException.class, () -> loader.loadExtensions(() -> {
                discoveries[0]++;
                return List.of(stub(missing.equals("graal") ? "graaljs" : "graal"), stub("ruby"));
            }));
            assertTrue(failure.getCause().getMessage().contains(missing));
            assertSame(failure, assertThrows(IllegalStateException.class, loader::getHighestPriorityExtension));
            assertSame(failure, assertThrows(IllegalStateException.class, () -> loader.loadExtensions(() -> {
                discoveries[0]++;
                return List.of(stub("graal"), stub("graaljs"));
            })));
            assertEquals(1, discoveries[0]);
        }
    }

    @Test
    void requiredInitializationFailuresAreTerminal() {
        for (String required : List.of("graal", "graaljs")) {
            var loader = new ExtensionLoader(null);
            int[] initializations = {0};
            var broken = new Extension() {
                @Override
                public String getExtensionName() {
                    return required;
                }

                @Override
                public void init(Core<?, ?> runner) {
                    initializations[0]++;
                    throw new NoClassDefFoundError("Missing runtime");
                }
            };
            var failure = assertThrows(IllegalStateException.class, () -> loader.loadExtensions(() ->
                    List.of(broken, stub(required.equals("graal") ? "graaljs" : "graal"), stub("ruby"))));
            assertTrue(failure.getCause().getMessage().contains(required));
            assertSame(failure, assertThrows(IllegalStateException.class, loader::getHighestPriorityExtension));
            assertSame(failure, assertThrows(IllegalStateException.class, loader::loadExtensions));
            assertEquals(1, initializations[0]);
        }
    }

    @Test
    void uncaughtInitializationErrorsDoNotReplayProviders() {
        var loader = new ExtensionLoader(null);
        int[] initializations = {0};
        var broken = new Extension() {
            @Override
            public String getExtensionName() {
                return "broken";
            }

            @Override
            public void init(Core<?, ?> runner) {
                initializations[0]++;
                throw new AssertionError("Provider error");
            }
        };
        var failure = assertThrows(IllegalStateException.class, () -> loader.loadExtensions(() ->
                List.of(stub("graal"), stub("graaljs"), broken)));
        assertTrue(failure.getCause() instanceof AssertionError);
        assertSame(failure, assertThrows(IllegalStateException.class, loader::getAllExtensions));
        assertSame(failure, assertThrows(IllegalStateException.class, loader::loadExtensions));
        assertEquals(1, initializations[0]);
    }

    @Test
    void concurrentLookupWaitsForTheFailedLoad() throws Exception {
        var loader = new ExtensionLoader(null);
        var entered = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var load = executor.submit(() -> assertThrows(IllegalStateException.class, () -> loader.loadExtensions(() -> {
                entered.countDown();
                try {
                    release.await();
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
                throw new IllegalStateException("Discovery failed");
            })));
            assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS));
            var lookup = executor.submit(() -> assertThrows(IllegalStateException.class, loader::getHighestPriorityExtension));
            release.countDown();
            assertSame(load.get(5, java.util.concurrent.TimeUnit.SECONDS), lookup.get(5, java.util.concurrent.TimeUnit.SECONDS));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void discoveryErrorsAreTerminal() {
        var loader = new ExtensionLoader(null);
        var failure = assertThrows(IllegalStateException.class, () -> loader.loadExtensions(() -> {
            throw new AssertionError("Discovery failed");
        }));
        assertTrue(failure.getCause() instanceof AssertionError);
        assertSame(failure, assertThrows(IllegalStateException.class, loader::getAllLanguageExtensions));
        assertSame(failure, assertThrows(IllegalStateException.class, loader::loadExtensions));
    }

    @Test
    void highestPriorityLookupDuringInitializationDoesNotCachePartialState() {
        var loader = new ExtensionLoader(null);
        var low = new TestLanguage("ruby", 0);
        var graal = new TestLanguage("graal", 1000) {
            @Override
            public void init(Core<?, ?> runner) {
                loader.getAllLanguageExtensions().add(low);
                assertSame(low, loader.getHighestPriorityExtension());
            }
        };
        loader.loadExtensions(() -> List.of(graal, stub("graaljs")));
        assertSame(graal, loader.getHighestPriorityExtension());
    }

    private static class TestLanguage implements LanguageExtension {
        private final String name;
        private final int priority;

        TestLanguage(String name, int priority) {
            this.name = name;
            this.priority = priority;
        }

        @Override public String getExtensionName() { return name; }
        @Override public void init(Core<?, ?> runner) { }
        @Override public int getPriority() { return priority; }
        @Override public ExtMatch extensionMatch(java.io.File file) { return ExtMatch.NOT_MATCH; }
        @Override public String defaultFileExtension() { return "js"; }
        @Override public xyz.wagyourtail.jsmacros.core.language.BaseLanguage<?, ?> getLanguage(Core<?, ?> runner) { return null; }
        @Override public xyz.wagyourtail.jsmacros.core.language.BaseWrappedException<?> wrapException(Throwable error) { return null; }
        @Override public boolean isGuestObject(Object object) { return false; }
    }

    @Test
    void dedupeByName_keepsFirstOccurrencePerName() {
        Extension first = stub("a");
        Extension dupe = stub("a");
        Extension other = stub("b");

        List<Extension> result = ExtensionLoader.dedupeByName(List.of(first, dupe, other));

        assertEquals(2, result.size());
        assertSame(first, result.stream()
                .filter(e -> e.getExtensionName().equals("a"))
                .findFirst()
                .orElseThrow());
    }
}
