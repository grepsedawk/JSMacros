package xyz.wagyourtail.jsmacros.test;

import org.junit.jupiter.api.BeforeAll;
import xyz.wagyourtail.jsmacros.graal.GraalExtension;
import xyz.wagyourtail.jsmacros.graal.js.JsExtension;
import xyz.wagyourtail.jsmacros.core.Core;
import xyz.wagyourtail.jsmacros.core.EventLockWatchdog;
import xyz.wagyourtail.jsmacros.core.event.IEventListener;
import xyz.wagyourtail.jsmacros.core.event.impl.EventCustom;
import xyz.wagyourtail.jsmacros.core.language.EventContainer;
import xyz.wagyourtail.jsmacros.test.stubs.CoreInstanceCreator;
import xyz.wagyourtail.jsmacros.test.stubs.EventRegistryStub;
import xyz.wagyourtail.jsmacros.test.stubs.ProfileStub;

import java.util.List;
import java.util.Queue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class BaseTest {

    private static final Core<ProfileStub, EventRegistryStub> core = CoreInstanceCreator.createCore();

    public abstract String getLang();

    public static void awaitQueuedTasks(Queue<?> tasks, int expectedCount) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1);
        synchronized (tasks) {
            while (tasks.toArray().length < expectedCount) {
                long remaining = deadline - System.nanoTime();
                assertTrue(remaining > 0, "Timed out waiting for " + expectedCount + " queued tasks");
                TimeUnit.NANOSECONDS.timedWait(tasks, remaining);
            }
        }
    }

    public EventCustom runTestScript(String script) throws InterruptedException {
        return runTestScript(script, 10000);
    }

    public EventCustom runTestScript(String script, int timeout) throws InterruptedException {
        EventCustom event = new EventCustom(core, "test");
        EventContainer<?> ev = core.exec(getLang(), script, null, event, null, null);
        EventLockWatchdog.startWatchdog(ev, IEventListener.NULL, timeout);
        ev.awaitLock(() -> {});
        return event;
    }

    @BeforeAll
    public static void init() throws Exception {
        if (core.extensions.notLoaded()) {
            core.extensions.loadExtensions(() -> List.of(new GraalExtension(), new JsExtension()));
        }
        ((GraalExtension) core.extensions.getExtensionForName("graal")).getPythonWarmup().toCompletableFuture().get(60, TimeUnit.SECONDS);
    }

}
