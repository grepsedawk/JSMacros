// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.core.test;

import org.graalvm.polyglot.Context;
import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import xyz.wagyourtail.jsmacros.core.Core;
import xyz.wagyourtail.jsmacros.core.MethodWrapper;
import xyz.wagyourtail.jsmacros.core.config.BaseProfile;
import xyz.wagyourtail.jsmacros.core.config.CoreConfigV2;
import xyz.wagyourtail.jsmacros.core.event.impl.EventCustom;
import xyz.wagyourtail.jsmacros.core.language.BaseScriptContext;
import xyz.wagyourtail.jsmacros.core.language.EventContainer;
import xyz.wagyourtail.jsmacros.core.library.impl.classes.WrappedScript;
import xyz.wagyourtail.jsmacros.graal.language.impl.GraalLanguageDefinition;
import xyz.wagyourtail.jsmacros.graal.language.impl.GraalScriptContext;
import xyz.wagyourtail.jsmacros.graal.library.impl.FWrapper;
import xyz.wagyourtail.jsmacros.test.BaseTest;
import xyz.wagyourtail.jsmacros.test.stubs.CoreInstanceCreator;
import xyz.wagyourtail.jsmacros.test.stubs.EventRegistryStub;
import xyz.wagyourtail.jsmacros.test.stubs.ProfileStub;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ScriptTurnTest extends BaseTest {

    @Override
    public String getLang() {
        return "js";
    }

    @Language("js")
    private static final String COMPLETION_CALLBACK = """
            const Thread = Java.type('java.lang.Thread');
            let result = null;
            const child = JsMacros.runScript('js', 'Time.sleep(10)', JavaWrapper.methodToJava(() => {
                const thread = Thread.currentThread();
                result = [context.getCtx().isActiveThread(thread), child.getCtx().isActiveThread(thread),
                    child.getCtx().getBoundThreads().contains(thread)];
            }));
            while (result === null) Time.sleep(10);
            event.putString('test', JSON.stringify(result));
            """;

    @Test
    public void completionCallbackHoldsOnlyTheParentTurn() throws InterruptedException {
        assertEquals("[true,false,true]", runTestScript(COMPLETION_CALLBACK).getString("test"));
    }

    @Language("js")
    private static final String NESTED_CALL = """
            const Thread = Java.type('java.lang.Thread');
            let result = null;
            let child = null;
            const shared = JsMacros.createCustomEvent('ScriptTurnNested');
            shared.putObject('probe', JavaWrapper.methodToJava(() => {
                const thread = Thread.currentThread();
                result = [context.getCtx().isActiveThread(thread), child.getCtx().isActiveThread(thread)];
            }));
            child = JsMacros.runScript('js', "event.getObject('probe').run()", null, shared, null);
            while (result === null) Time.sleep(10);
            event.putString('test', JSON.stringify(result));
            """;

    @Test
    public void nestedCallHoldsBothTurns() throws InterruptedException {
        assertEquals("[true,true]", runTestScript(NESTED_CALL).getString("test"));
    }

    @Test
    public void turnLookupDoesNotWaitForAClosingContext() throws Exception {
        EventCustom shared = new EventCustom(CoreInstanceCreator.core, "test");
        Semaphore gate = new Semaphore(0);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch closing = new CountDownLatch(1);
        shared.putObject("gate", gate);
        shared.putObject("entered", entered);
        EventContainer<?> script = CoreInstanceCreator.core.exec("js", """
                event.getObject('entered').countDown();
                event.getObject('gate').acquireUninterruptibly();
                """, null, shared, null, null);
        BaseScriptContext<?> ctx = script.getCtx();
        Thread scriptThread = ctx.getMainThread();
        ExecutorService executor = Executors.newFixedThreadPool(3);
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            Future<?> close = executor.submit(() -> {
                synchronized (ctx) {
                    closing.countDown();
                    ctx.closeContext();
                }
            });
            assertTrue(closing.await(5, TimeUnit.SECONDS));
            Future<Set<Thread>> boundThreads = executor.submit(ctx::getBoundThreads);
            assertThrows(TimeoutException.class, () -> boundThreads.get(500, TimeUnit.MILLISECONDS));
            assertTrue(executor.submit(() -> ctx.isActiveThread(scriptThread)).get(500, TimeUnit.MILLISECONDS));
            gate.release();
            close.get(5, TimeUnit.SECONDS);
            boundThreads.get(5, TimeUnit.SECONDS);
        } finally {
            gate.release();
            executor.shutdownNow();
            ctx.closeContext();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    public void foreignCallKeepsTheCallersJoinMark() throws InterruptedException {
        EventCustom shared = new EventCustom(CoreInstanceCreator.core, "test");
        EventContainer<?> script = CoreInstanceCreator.core.exec("js", """
                event.putObject('fn', JavaWrapper.methodToJava(() => 1));
                Time.sleep(5000);
                """, null, shared, null, null);
        for (int attempt = 0; shared.getObject("fn") == null && attempt < 500; attempt++) {
            Thread.sleep(10);
        }
        MethodWrapper<?, ?, ?, ?> fn = (MethodWrapper<?, ?, ?, ?>) shared.getObject("fn");
        assertNotNull(fn);
        Set<Thread> joined = CoreInstanceCreator.core.profile.joinedThreadStack;
        Thread thread = Thread.currentThread();
        joined.add(thread);
        try {
            fn.get();
            assertTrue(joined.contains(thread));
        } finally {
            joined.remove(thread);
            script.getCtx().closeContext();
        }
    }

    @Test
    public void foreignWaitCleanupKeepsTheCallersJoinedEvent() throws Exception {
        String name = "ScriptTurnForeignWait";
        new EventCustom(CoreInstanceCreator.core, name).registerEvent();
        assertForeignWaitKeepsTheCallersJoinedEvent(name, "JsMacros.waitForEvent('%s', false, null, waiting)".formatted(name), false);
    }

    @Test
    public void unjoinedDeliveryToAForeignJoinedWaitKeepsTheCallersJoinedEvent() throws Exception {
        String name = "ScriptTurnForeignJoinedWait";
        assertForeignWaitKeepsTheCallersJoinedEvent(name, """
                JsMacros.waitForEvent('ANYTHING', true,
                    JavaWrapper.methodToJava(e => String(e.getEventName()) === 'Custom' && String(e.eventName) === '%s'), waiting)
                """.formatted(name), true);
    }

    private static void assertForeignWaitKeepsTheCallersJoinedEvent(String name, String wait, boolean joinable) throws Exception {
        EventCustom shared = new EventCustom(CoreInstanceCreator.core, "test");
        CountDownLatch published = new CountDownLatch(1);
        CountDownLatch waiting = new CountDownLatch(1);
        CountDownLatch delivered = new CountDownLatch(1);
        CountDownLatch released = new CountDownLatch(1);
        Semaphore finish = new Semaphore(0);
        shared.putObject("published", published);
        shared.putObject("waiting", waiting);
        shared.putObject("delivered", delivered);
        shared.putObject("released", released);
        shared.putObject("finish", finish);
        shared.putObject("profile", CoreInstanceCreator.core.profile);
        EventContainer<?> foreign = CoreInstanceCreator.core.exec("js", """
                event.putObject('fn', JavaWrapper.methodToJava(() => {
                    const waiting = JavaWrapper.methodToJava(() => event.getObject('waiting').countDown());
                    %s;
                }));
                event.getObject('published').countDown();
                Time.sleep(10000);
                """.formatted(wait), null, shared, null, null);
        Set<Thread> joined = CoreInstanceCreator.core.profile.joinedThreadStack;
        Thread caller = Thread.currentThread();
        CoreConfigV2 config = CoreInstanceCreator.core.config.getOptions(CoreConfigV2.class);
        long maxLockTime = config.maxLockTime;
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            assertTrue(published.await(5, TimeUnit.SECONDS));
            Future<?> delivery = executor.submit(() -> {
                assertTrue(waiting.await(5, TimeUnit.SECONDS));
                EventCustom event = new EventCustom(CoreInstanceCreator.core, name);
                event.joinable = joinable;
                event.trigger();
                delivered.countDown();
                return null;
            });
            config.maxLockTime = 5000;
            assertTrue(joined.add(caller));
            new WrappedScript<>(CoreInstanceCreator.core, event -> {
                EventContainer<?> outer = CoreInstanceCreator.core.exec("js", """
                        const profile = event.getObject('profile');
                        while (!profile.checkJoinedThreadStack()) Time.sleep(1);
                        event.getObject('fn').run();
                        event.getObject('delivered').await(5, java.util.concurrent.TimeUnit.SECONDS);
                        event.putBoolean('outerLocked', context.isLocked());
                        event.putBoolean('joined', profile.checkJoinedThreadStack());
                        context.releaseLock();
                        event.putBoolean('joinedAfterRelease', profile.checkJoinedThreadStack());
                        event.getObject('released').countDown();
                        event.getObject('finish').acquireUninterruptibly();
                        """, null, shared, null, error -> shared.putObject("error", error));
                shared.putObject("outer", outer);
                return (EventContainer<BaseScriptContext<?>>) outer;
            }, false).run();
            assertNull(shared.getObject("error"));
            assertTrue(released.await(5, TimeUnit.SECONDS));
            delivery.get(5, TimeUnit.SECONDS);
            assertTrue(shared.getBoolean("outerLocked"));
            assertTrue(shared.getBoolean("joined"));
            assertFalse(shared.getBoolean("joinedAfterRelease"));
        } finally {
            finish.release();
            joined.remove(caller);
            config.maxLockTime = maxLockTime;
            foreign.getCtx().closeContext();
            EventContainer<?> outer = (EventContainer<?>) shared.getObject("outer");
            if (outer != null) outer.getCtx().closeContext();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    public void interruptedDispatchDoesNotRecreateTheJoinMark(@TempDir Path directory) throws Exception {
        Core<InterruptedDispatchProfile, EventRegistryStub> core = new Core<>(
                EventRegistryStub::new, InterruptedDispatchProfile::new,
                directory.resolve("config").toFile(), directory.resolve("macro").toFile(),
                LoggerFactory.getLogger("InterruptedDispatchTest"));
        InterruptedDispatchProfile profile = core.profile;
        EventCustom result = new EventCustom(core, "test");
        GraalScriptContext script = new GraalScriptContext(core, result, null);
        Context context = Context.newBuilder("js").allowAllAccess(true).build();
        script.setContext(context);
        try {
            EventContainer<GraalScriptContext> lock = new EventContainer<>(script);
            context.getBindings("js").putMember("profile", profile);
            context.getBindings("js").putMember("lock", lock);
            context.getBindings("js").putMember("result", result);
            context.getBindings("js").putMember("script", script);
            MethodWrapper<?, ?, ?, ?> callback = new FWrapper(script, GraalLanguageDefinition.class).methodToJava(
                    context.eval("js", """
                            () => {
                                profile.awaitEmitterInterruption();
                                lock.releaseLock();
                                result.putBoolean('joinedAfterRelease', profile.checkJoinedThreadStack());
                                result.putBoolean('lockStillHeld', lock.isLocked());
                                result.putBoolean('active', script.isActiveThread(Java.type('java.lang.Thread').currentThread()));
                            }
                            """));
            AtomicReference<Throwable> callbackError = new AtomicReference<>();
            Thread listener = new Thread(() -> {
                try {
                    callback.run();
                } catch (Throwable error) {
                    callbackError.set(error);
                }
            });
            listener.setDaemon(true);
            profile.listener = listener;
            lock.setLockThread(listener);
            AtomicReference<Throwable> emitterError = new AtomicReference<>();
            Thread emitter = new Thread(() -> {
                try {
                    profile.awaitEventLock(lock, true);
                } catch (Throwable error) {
                    emitterError.set(error);
                }
            });
            emitter.setDaemon(true);
            try {
                emitter.start();
                awaitWaiting(emitter);
                assertTrue(profile.joinedThreadStack.contains(listener));
                listener.start();
                assertTrue(profile.checkpoint.await(5, TimeUnit.SECONDS));
                emitter.interrupt();
                emitter.join(5000);
                assertFalse(emitter.isAlive());
                assertInstanceOf(InterruptedException.class, emitterError.get());
                assertFalse(profile.joinedThreadStack.contains(listener));
                profile.resume.countDown();
                listener.join(5000);
                assertFalse(listener.isAlive());
                assertNull(callbackError.get());
                assertTrue(result.getBoolean("active"));
                assertFalse(result.getBoolean("lockStillHeld"));
                assertFalse(result.getBoolean("joinedAfterRelease"));
            } finally {
                profile.resume.countDown();
                emitter.interrupt();
                lock.releaseLock();
                listener.join(5000);
                emitter.join(5000);
            }
        } finally {
            script.closeContext();
        }
    }

    public static class InterruptedDispatchProfile extends ProfileStub {
        private final CountDownLatch checkpoint = new CountDownLatch(1);
        private final CountDownLatch resume = new CountDownLatch(1);
        private final AtomicBoolean intercepted = new AtomicBoolean();
        private Thread listener;

        public InterruptedDispatchProfile(Core<?, ?> runner, Logger logger) {
            super(runner, logger);
        }

        @Override
        public boolean checkJoinedThreadStack() {
            boolean joined = super.checkJoinedThreadStack();
            if (Thread.currentThread() == listener && joined && intercepted.compareAndSet(false, true)) {
                awaitEmitterInterruption();
            }
            return joined;
        }

        public void awaitEmitterInterruption() {
            checkpoint.countDown();
            try {
                assertTrue(resume.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                throw new AssertionError(error);
            }
        }
    }

    @Test
    public void releasedLockLeavesNoJoinMark() throws InterruptedException {
        Thread lockThread = new Thread(() -> {});
        EventContainer<BaseScriptContext<?>> lock = lockedOn(lockThread);
        lock.releaseLock();
        profile().awaitEventLock(lock, true);
        assertFalse(profile().joinedThreadStack.contains(lockThread));
    }

    @Test
    public void releaseRemovesTheJoinMarkBeforeReturning() throws InterruptedException {
        Thread lockThread = new Thread(() -> {});
        EventContainer<BaseScriptContext<?>> lock = lockedOn(lockThread);
        AtomicReference<Throwable> error = new AtomicReference<>();
        Thread waiter = awaitJoined(lock, error);
        awaitWaiting(waiter);
        assertTrue(profile().joinedThreadStack.contains(lockThread));
        lock.releaseLock();
        assertFalse(profile().joinedThreadStack.contains(lockThread));
        waiter.join(5000);
        assertFalse(waiter.isAlive());
        assertNull(error.get());
    }

    @Test
    public void overlappingJoinedWaitsKeepTheMarkUntilBothRelease() throws InterruptedException {
        Thread lockThread = new Thread(() -> {});
        EventContainer<BaseScriptContext<?>> outer = lockedOn(lockThread);
        EventContainer<BaseScriptContext<?>> inner = lockedOn(lockThread);
        AtomicReference<Throwable> error = new AtomicReference<>();
        Thread outerWaiter = awaitJoined(outer, error);
        Thread innerWaiter = awaitJoined(inner, error);
        awaitWaiting(outerWaiter);
        awaitWaiting(innerWaiter);
        outer.releaseLock();
        assertTrue(profile().joinedThreadStack.contains(lockThread));
        inner.releaseLock();
        assertFalse(profile().joinedThreadStack.contains(lockThread));
        outerWaiter.join(5000);
        innerWaiter.join(5000);
        assertNull(error.get());
    }

    @Test
    public void interruptedJoinedWaitRemovesOnlyItsOwnMark() throws InterruptedException {
        Thread lockThread = new Thread(() -> {});
        EventContainer<BaseScriptContext<?>> abandoned = lockedOn(lockThread);
        AtomicReference<Throwable> abandonedError = new AtomicReference<>();
        Thread abandonedWaiter = awaitJoined(abandoned, abandonedError);
        awaitWaiting(abandonedWaiter);
        abandonedWaiter.interrupt();
        abandonedWaiter.join(5000);
        assertInstanceOf(InterruptedException.class, abandonedError.get());
        assertFalse(profile().joinedThreadStack.contains(lockThread));

        EventContainer<BaseScriptContext<?>> current = lockedOn(lockThread);
        AtomicReference<Throwable> error = new AtomicReference<>();
        Thread waiter = awaitJoined(current, error);
        awaitWaiting(waiter);
        abandoned.releaseLock();
        assertTrue(profile().joinedThreadStack.contains(lockThread));
        current.releaseLock();
        assertFalse(profile().joinedThreadStack.contains(lockThread));
        waiter.join(5000);
        assertNull(error.get());
    }

    private static BaseProfile profile() {
        return CoreInstanceCreator.core.profile;
    }

    private static EventContainer<BaseScriptContext<?>> lockedOn(Thread lockThread) {
        EventContainer<BaseScriptContext<?>> lock = new EventContainer<>(null);
        lock.setLockThread(lockThread);
        return lock;
    }

    private static Thread awaitJoined(EventContainer<?> lock, AtomicReference<Throwable> error) {
        Thread waiter = new Thread(() -> {
            try {
                profile().awaitEventLock(lock, true);
            } catch (Throwable e) {
                error.set(e);
            }
        });
        waiter.setDaemon(true);
        waiter.start();
        return waiter;
    }

    private static void awaitWaiting(Thread waiter) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (waiter.getState() != Thread.State.WAITING) {
            assertTrue(waiter.isAlive() && System.nanoTime() < deadline, "waiter never started waiting");
            Thread.onSpinWait();
        }
    }

    @Test
    public void failingBeforeWaitingUnregisters() throws InterruptedException {
        String name = "ScriptTurnBefore";
        new EventCustom(CoreInstanceCreator.core, name).registerEvent();
        EventCustom result = runTestScript("""
                try {
                    JsMacros.waitForEvent('%s', null, JavaWrapper.methodToJava(() => { throw new Error('before'); }));
                } catch (e) {
                    event.putString('test', String(e));
                }
                """.formatted(name));
        assertTrue(result.getString("test").contains("before"));
        assertTrue(CoreInstanceCreator.core.eventRegistry.getListeners(name).isEmpty());
        assertDeliveriesReturn(name, 1);
    }

    @Test
    public void failingFilterReleasesRacingDeliveries() throws InterruptedException {
        String name = "ScriptTurnFilter";
        new EventCustom(CoreInstanceCreator.core, name).registerEvent();
        EventCustom shared = new EventCustom(CoreInstanceCreator.core, "test");
        shared.putObject("marks", CoreInstanceCreator.core.profile.eventWaitCallbackThreads);
        Throwable[] error = {null};
        CoreInstanceCreator.core.exec("js", """
                const Thread = Java.type('java.lang.Thread');
                const marks = event.getObject('marks');
                try {
                    JsMacros.waitForEvent('%s', JavaWrapper.methodToJava(() => {
                        event.putBoolean('marked', marks.contains(Thread.currentThread()));
                        Thread.sleep(300);
                        throw new Error('filter');
                    }), JavaWrapper.methodToJava(() => event.putBoolean('ready', true)));
                } catch (e) {
                    event.putString('test', String(e));
                }
                event.putBoolean('unmarked', !marks.contains(Thread.currentThread()));
                """.formatted(name), null, shared, null, e -> error[0] = e);
        for (int attempt = 0; shared.getBoolean("ready") == null && attempt < 500; attempt++) {
            Thread.sleep(10);
        }
        assertDeliveriesReturn(name, 2);
        for (int attempt = 0; shared.getBoolean("unmarked") == null && attempt < 500; attempt++) {
            Thread.sleep(10);
        }
        assertNull(error[0]);
        assertTrue(shared.getBoolean("marked"));
        assertTrue(shared.getBoolean("unmarked"));
        assertTrue(shared.getString("test").contains("Error thrown in filter"));
        assertTrue(CoreInstanceCreator.core.eventRegistry.getListeners(name).isEmpty());
    }

    private static void assertDeliveriesReturn(String name, int count) throws InterruptedException {
        List<Thread> deliveries = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Thread delivery = new Thread(() -> new EventCustom(CoreInstanceCreator.core, name).trigger());
            delivery.setDaemon(true);
            delivery.start();
            deliveries.add(delivery);
        }
        for (Thread delivery : deliveries) {
            delivery.join(5000);
            assertFalse(delivery.isAlive(), "event delivery is still waiting on the abandoned listener");
        }
    }

}
