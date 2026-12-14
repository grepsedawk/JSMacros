// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.core.test;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import xyz.wagyourtail.jsmacros.core.Core;
import xyz.wagyourtail.jsmacros.core.config.CoreConfigV2;
import xyz.wagyourtail.jsmacros.core.config.ScriptTrigger;
import xyz.wagyourtail.jsmacros.core.event.impl.EventCustom;
import xyz.wagyourtail.jsmacros.core.extensions.LanguageExtension;
import xyz.wagyourtail.jsmacros.core.language.BaseLanguage;
import xyz.wagyourtail.jsmacros.core.language.BaseWrappedException;
import xyz.wagyourtail.jsmacros.core.service.ServiceTrigger;
import xyz.wagyourtail.jsmacros.graal.GraalExtension;
import xyz.wagyourtail.jsmacros.graal.js.JsExtension;
import xyz.wagyourtail.jsmacros.graal.language.impl.GraalLanguageDefinition;
import xyz.wagyourtail.jsmacros.test.stubs.EventRegistryStub;
import xyz.wagyourtail.jsmacros.test.stubs.ProfileStub;

import java.io.File;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class LanguageAvailabilityTest {
    static final List<String> PYTHON_ALIASES = List.of("py", ".py", "python", ".python", "PY", ".PY", "PYTHON", ".PYTHON", "PyThOn", ".PyThOn");

    @TempDir
    Path directory;

    @Test
    void missingPythonUsesAsyncErrorsWithoutChangingOtherFallbacks() throws Exception {
        runWithout("python-");
    }

    @Test
    void missingJavaScriptCannotFallBackToAnotherLanguage() throws Exception {
        runWithout("js-language-");
    }

    private void runWithout(String excludedPrefix) throws Exception {
        var classpath = new LinkedHashSet<>(Arrays.asList(System.getProperty("java.class.path").split(File.pathSeparator)));
        for (ClassLoader loader = getClass().getClassLoader(); loader != null; loader = loader.getParent()) {
            if (loader instanceof URLClassLoader urls) {
                for (var url : urls.getURLs()) classpath.add(Path.of(url.toURI()).toString());
            }
        }
        String filtered = classpath.stream()
                .filter(path -> !Path.of(path).getFileName().toString().startsWith(excludedPrefix))
                .collect(Collectors.joining(File.pathSeparator));
        Path output = directory.resolve("output.log");
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-ea", "-cp", filtered, Probe.class.getName(), excludedPrefix, directory.toString())
                .redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertTrue(process.waitFor(60, TimeUnit.SECONDS), "Runtime probe timed out");
            assertEquals(0, process.exitValue(), () -> {
                try {
                    return Files.readString(output);
                } catch (java.io.IOException e) {
                    throw new RuntimeException(e);
                }
            });
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    public static class Probe {
        public static void main(String[] args) throws Exception {
            Path directory = Path.of(args[1]);
            var core = new Core<>(EventRegistryStub::new, CapturingProfile::new,
                    directory.resolve("config").toFile(), directory.resolve("macros").toFile(), LoggerFactory.getLogger("test"));
            if (args[0].equals("js-language-")) {
                assertFalse(GraalLanguageDefinition.isJsInstalled);
                var failure = assertThrows(IllegalStateException.class, () -> core.extensions.loadExtensions(() ->
                        List.of(new GraalExtension(), new JsExtension(), new OtherLanguage())));
                assertSame(failure, assertThrows(IllegalStateException.class, core.extensions::getHighestPriorityExtension));
                assertSame(failure, assertThrows(IllegalStateException.class, core.extensions::loadExtensions));
                assertTrue(causes(failure).contains("JavaScript runtime is missing"));
                return;
            }

            assertFalse(GraalLanguageDefinition.engine.getLanguages().containsKey("python"));
            var graal = new GraalExtension();
            core.extensions.loadExtensions(() -> List.of(graal, new JsExtension()));
            graal.getPythonWarmup().toCompletableFuture().get(5, TimeUnit.SECONDS);
            for (String language : PYTHON_ALIASES) {
                for (File fakeFile : new File[]{null, new File("script.py")}) {
                    var error = new CompletableFuture<Throwable>();
                    core.exec(language, "throw new Error('Python ran as JavaScript')", fakeFile, null,
                            () -> error.completeExceptionally(new AssertionError("Python ran as JavaScript")), error::complete);
                    assertMissingPython(error.get(10, TimeUnit.SECONDS));
                }
            }

            for (String extension : List.of("py", "PY")) {
                Path script = Files.writeString(directory.resolve("script." + extension), "throw new Error('Python ran as JavaScript')");
                var trigger = new ScriptTrigger(ScriptTrigger.TriggerType.EVENT, "test", script, true, false);
                var error = new CompletableFuture<Throwable>();
                core.exec(trigger, null, () -> error.completeExceptionally(new AssertionError("Python file ran as JavaScript")), error::complete);
                assertMissingPython(error.get(10, TimeUnit.SECONDS));
            }
            Path file = directory.resolve("script.py");

            core.config.getOptions(CoreConfigV2.class).services.put("python", new ServiceTrigger(file, true));
            assertDoesNotThrow(core.services::load);
            assertMissingPython(core.profile.errors.poll(10, TimeUnit.SECONDS));

            Path unknown = Files.writeString(directory.resolve("script.unknown"), "event.putString('result', 'js')");
            var completed = new CompletableFuture<Void>();
            var event = new EventCustom(core, "test");
            core.exec(new ScriptTrigger(ScriptTrigger.TriggerType.EVENT, "test", unknown, true, false), event,
                    () -> completed.complete(null), completed::completeExceptionally);
            completed.get(15, TimeUnit.SECONDS);
            assertEquals("js", event.getString("result"));
            assertThrows(AssertionError.class, () -> core.exec("unknown", "", null, null, null, null));
        }

        private static void assertMissingPython(Throwable error) {
            assertNotNull(error);
            assertInstanceOf(IllegalStateException.class, error);
            assertTrue(error.getMessage().contains("Install jsmacros-python in mods/"), error.getMessage());
        }

        private static String causes(Throwable failure) {
            StringBuilder result = new StringBuilder();
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) result.append(cause.getMessage()).append('\n');
            return result.toString();
        }
    }

    public static class CapturingProfile extends ProfileStub {
        final LinkedBlockingQueue<Throwable> errors = new LinkedBlockingQueue<>();

        public CapturingProfile(Core<?, ?> core, Logger logger) { super(core, logger); }

        @Override
        public void logError(Throwable error) { errors.add(error); }
    }

    private static class OtherLanguage implements LanguageExtension {
        @Override public String getExtensionName() { return "ruby"; }
        @Override public void init(Core<?, ?> runner) { }
        @Override public int getPriority() { return 0; }
        @Override public ExtMatch extensionMatch(File file) { return ExtMatch.MATCH; }
        @Override public String defaultFileExtension() { return "rb"; }
        @Override public BaseLanguage<?, ?> getLanguage(Core<?, ?> runner) { throw new AssertionError("Optional language used"); }
        @Override public BaseWrappedException<?> wrapException(Throwable error) { return null; }
        @Override public boolean isGuestObject(Object object) { return false; }
    }
}
