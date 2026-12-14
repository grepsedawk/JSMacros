package xyz.wagyourtail.jsmacros.core.test;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import xyz.wagyourtail.jsmacros.core.config.ScriptTrigger;
import xyz.wagyourtail.jsmacros.core.event.impl.EventCustom;
import xyz.wagyourtail.jsmacros.test.BaseTest;
import xyz.wagyourtail.jsmacros.test.stubs.CoreInstanceCreator;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PyTest extends BaseTest {
    @TempDir
    Path directory;

    @Language("py")
    private static final String PYTHON_ONLY_SCRIPT = """
            values = [n * 2 for n in range(3)]
            event.putString('test', str(values))
            """;

    @Test
    public void aliasesExecutePythonWithAndWithoutAFakeFile() throws Exception {
        var core = CoreInstanceCreator.core;
        for (String language : LanguageAvailabilityTest.PYTHON_ALIASES) {
            for (File fakeFile : new File[]{null, new File("script.py")}) {
                var event = new EventCustom(core, "test");
                var completed = new CompletableFuture<Void>();
                core.exec(language, PYTHON_ONLY_SCRIPT, fakeFile, event,
                        () -> completed.complete(null), completed::completeExceptionally);
                completed.get(15, TimeUnit.SECONDS);
                assertEquals("[0, 2, 4]", event.getString("test"), language);
            }
        }
    }

    @Test
    public void uppercasePythonFilesExecutePython() throws Exception {
        var core = CoreInstanceCreator.core;
        Path file = Files.writeString(directory.resolve("script.PY"), PYTHON_ONLY_SCRIPT);
        var event = new EventCustom(core, "test");
        var completed = new CompletableFuture<Void>();
        var trigger = new ScriptTrigger(ScriptTrigger.TriggerType.EVENT, "test", file, true, false);
        core.exec(trigger, event, () -> completed.complete(null), completed::completeExceptionally);
        completed.get(15, TimeUnit.SECONDS);
        assertEquals("[0, 2, 4]", event.getString("test"));
    }

    @Override
    public String getLang() {
        return "py";
    }

    @Language("py")
    private final String TEST_SCRIPT = """
            import json
            import java
            Test = java.type('xyz.wagyourtail.jsmacros.test.BaseTest')
            tasks = context.getCtx().tasks
            order = []
            
            def a():
                order.append(1)
                print(1)
                event.putString("test", json.dumps(order))
            
            JavaWrapper.methodToJavaAsync(5, a).run()
            Test.awaitQueuedTasks(tasks, 2)

            def b():
                order.append(2)
                print(2)
                event.putString("test", json.dumps(order))
            
            JavaWrapper.methodToJavaAsync(5, b).run()
            Test.awaitQueuedTasks(tasks, 3)

            def c():
                order.append(3)
                print(3)
                event.putString("test", json.dumps(order))
            
            JavaWrapper.methodToJavaAsync(6, c).run()
            Test.awaitQueuedTasks(tasks, 4)
            order.append(0)
            print(0)
            JavaWrapper.deferCurrentTask(-2) # change priority of this thread from 5 -> 3
            event.putString("test", json.dumps(order))
            """;

    @Test
    public void test() throws InterruptedException {
        EventCustom custom = runTestScript(TEST_SCRIPT);
        assertEquals("[0, 3, 1, 2]", custom.getString("test"));
    }

    @Language("py")
    private final String TEST_SCRIPT_2 = """
            import json
            j = []
            a_steps = []
            b_steps = []
            a_done = False
            b_done = False
            
            def a():
                global a_done
                for atime in range(0, 500, 100):
                    a_steps.append(atime)
                    j.append(f'a {atime}')
                    Time.sleep(100)
                a_done = True
            
            JavaWrapper.methodToJavaAsync(a).run()

            def b():
                global b_done
                for btime in range(0, 550, 110):
                    b_steps.append(btime)
                    j.append(f'b {btime}')
                    Time.sleep(110)
                b_done = True

            JavaWrapper.methodToJavaAsync(b).run()
            JavaWrapper.deferCurrentTask(-1)

            while not a_done or not b_done:
                JavaWrapper.deferCurrentTask()

            j.append('c')
            event.putString("test", json.dumps(j))
            event.putString("aSteps", json.dumps(a_steps))
            event.putString("bSteps", json.dumps(b_steps))
            """;

    @Test
    public void test2() throws InterruptedException {
        EventCustom custom = runTestScript(TEST_SCRIPT_2);
        assertEquals("[0, 100, 200, 300, 400]", custom.getString("aSteps"));
        assertEquals("[0, 110, 220, 330, 440]", custom.getString("bSteps"));
        assertEquals(11, custom.getString("test").split(",").length);
        assertTrue(custom.getString("test").endsWith("\"c\"]"));
    }

    @Language("py")
    private final String TEST_SCRIPT_3 = """
            import json

            start = Time.time()
            a = []
            def long():
                a.append("long started")
                Time.sleep(5000)
                a.append('long finished')
                done()
            
            def rapid():
                a.append('rapid 1')
                Time.sleep(500)
                a.append('rapid 2')
                Time.sleep(500)
                a.append('rapid 3')
                Time.sleep(500)
                a.append('rapid 4')
                done()
            
            isDone = False
            def done():
                global isDone
                if len(a) == 6:
                    event.putString("test", json.dumps(a))
                    event.putDouble("time", Time.time() - start)
                    isDone = True
            
            def runAsync(fn):
                JavaWrapper.methodToJavaAsync(fn).run()
            
            runAsync(long)
            while len(a) == 0:
                JavaWrapper.deferCurrentTask()
            runAsync(rapid)
            while not isDone:
                JavaWrapper.deferCurrentTask()
            """;

    @Test
    public void test3() throws InterruptedException {
        EventCustom custom = runTestScript(TEST_SCRIPT_3);
        System.out.println("Time: " + custom.getDouble("time"));
        assertEquals("[\"long started\", \"rapid 1\", \"rapid 2\", \"rapid 3\", \"rapid 4\", \"long finished\"]", custom.getString("test"));
        assertTrue(custom.getDouble("time") > 5000);
        assertTrue(custom.getDouble("time") < 7000);
    }

}
