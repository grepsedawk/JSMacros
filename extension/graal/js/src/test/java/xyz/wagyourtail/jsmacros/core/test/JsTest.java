package xyz.wagyourtail.jsmacros.core.test;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;
import xyz.wagyourtail.jsmacros.core.event.impl.EventCustom;
import xyz.wagyourtail.jsmacros.test.BaseTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class JsTest extends BaseTest {

    @Test
    public void javaCollectionInterop() throws InterruptedException {
        EventCustom custom = runTestScript("""
                const list = new (Java.type("java.util.ArrayList"))();
                list.add("hello");
                list.add("world");
                event.putString("mapped", JSON.stringify(list.map(value => value.toUpperCase())));
                event.putInt("length", list.length);
                const visited = [];
                list.forEach(value => visited.push(value));
                event.putString("visited", JSON.stringify(visited));
                const map = new (Java.type("java.util.LinkedHashMap"))();
                map.put("key", "value");
                event.putString("entries", JSON.stringify([...map]));
                map.forEach((key, value) => event.putString("pair", key + "=" + value));
                event.putInt("size", map.size());
                """);
        assertEquals("[\"HELLO\",\"WORLD\"]", custom.getString("mapped"));
        assertEquals(2, custom.getInt("length"));
        assertEquals("[\"hello\",\"world\"]", custom.getString("visited"));
        assertEquals("[[\"key\",\"value\"]]", custom.getString("entries"));
        assertEquals("key=value", custom.getString("pair"));
        assertEquals(1, custom.getInt("size"));
    }

    @Test
    public void typeScriptContracts() throws InterruptedException {
        EventCustom custom = runTestScript("""
                const StringArray = Java.type("java.lang.String[]");
                const converted = Java.to(["hey"], "java.lang.String[]");
                const allocated = new StringArray(1);
                allocated[0] = "hey";
                event.putString("strings", [typeof converted[0], converted[0], allocated[0], JSON.stringify(Java.from(converted))].join(","));
                const list = new (Java.type("java.util.ArrayList"))();
                list.add("a");
                list.add("b");
                const array = list.toArray(length => new StringArray(length));
                event.putString("toArray", array.getClass().getName() + ":" + array.length);
                const scores = Java.type("java.util.Map").of("score", 1);
                event.putString("index", scores["score"] + ":" + scores["missing"]);
                const map = new (Java.type("java.util.HashMap"))();
                event.putString("set", String(map.set("a", 1) === map));
                event.putString("hostMap", [map.has("a"), JSON.stringify([...map.keys()]), JSON.stringify([...map.entries()]),
                    map.delete("a"), map.has("a")].join(","));
                map.put("k", 1);
                event.putString("nulls", [
                    map.get("missing"), map.put("new", 2), map.remove("missing"), map.putIfAbsent("other", 3), map.replace("missing", 4),
                    map.compute("absent", (key, value) => value), map.containsKey("absent"),
                    map.computeIfAbsent("none", key => null), map.containsKey("none"),
                    map.compute("k", () => null), map.containsKey("k"),
                    map.merge("new", 5, () => null), map.containsKey("new")
                ].map(String).join(","));
                const Optional = Java.type("java.util.Optional");
                event.putString("orElse", String(Optional.empty().orElse(null)) + ":" + Optional.of("present").orElse(null));
                event.joinable = true;
                """);
        assertEquals("string,hey,hey,[\"hey\"]", custom.getString("strings"));
        assertEquals("[Ljava.lang.String;:2", custom.getString("toArray"));
        assertEquals("1:undefined", custom.getString("index"));
        assertEquals("true", custom.getString("set"));
        assertEquals("true,[\"a\"],[[\"a\",1]],true,false", custom.getString("hostMap"));
        assertEquals("null,null,null,null,null,null,false,null,false,null,false,null,false", custom.getString("nulls"));
        assertEquals("null:present", custom.getString("orElse"));
        assertTrue(custom.joinable);
    }

    @Override
    public String getLang() {
        return "js";
    }

    @Language("js")
    private final String TEST_SCRIPT = """
            const Test = Java.type('xyz.wagyourtail.jsmacros.test.BaseTest');
            const tasks = context.getCtx().tasks;
            var order = []
            JavaWrapper.methodToJavaAsync(5, () => {
                order.push(1);
                event.putString("test", JSON.stringify(order));
            }).run();
            Test.awaitQueuedTasks(tasks, 2);
            JavaWrapper.methodToJavaAsync(5, () => {
                order.push(2);
                event.putString("test", JSON.stringify(order));
            }).run();
            Test.awaitQueuedTasks(tasks, 3);
            JavaWrapper.methodToJavaAsync(6, () => {
                order.push(3);
                event.putString("test", JSON.stringify(order));
            }).run();
            Test.awaitQueuedTasks(tasks, 4);
            order.push(0);
            JavaWrapper.deferCurrentTask(-2) // change priority of this thread from 5 -> 3
            event.putString("test", JSON.stringify(order));
        """;

    @Test
    public void test() throws InterruptedException {
        EventCustom custom = runTestScript(TEST_SCRIPT);
        assertEquals("[0,3,1,2]", custom.getString("test"));
    }

    @Language("js")
    private final String TEST_SCRIPT_2 = """
            var j = []
            var aSteps = []
            var bSteps = []
            var aDone = false
            var bDone = false
            JavaWrapper.methodToJavaAsync(() => {
                for (let atime = 0; atime < 500; atime += 100) {
                    aSteps.push(atime)
                    j.push(`a ${atime}`)
                    Time.sleep(100)
                }
                aDone = true
            }).run();
            JavaWrapper.methodToJavaAsync(() => {
                for (let btime = 0; btime < 550; btime += 110) {
                    bSteps.push(btime)
                    j.push(`b ${btime}`)
                    Time.sleep(110)
                }
                bDone = true
            }).run();
            JavaWrapper.deferCurrentTask(-1)
            while (!aDone || !bDone) {
                JavaWrapper.deferCurrentTask()
            }
            j.push('c');
            event.putString("test", JSON.stringify(j))
            event.putString("aSteps", JSON.stringify(aSteps))
            event.putString("bSteps", JSON.stringify(bSteps))
            """;

    @Test
    public void test2() throws InterruptedException {
        EventCustom custom = runTestScript(TEST_SCRIPT_2);
        assertEquals("[0,100,200,300,400]", custom.getString("aSteps"));
        assertEquals("[0,110,220,330,440]", custom.getString("bSteps"));
        assertEquals(11, custom.getString("test").split(",").length);
        assertTrue(custom.getString("test").endsWith("\"c\"]"));
    }

    @Language("js")
    private final String TEST_SCRIPT_3 = """
            const start = Time.time()
            let a = []
            function long() {
                a.push("long started");
                Time.sleep(5000);
                a.push('long finished');
                done()
            }
            function rapid() {
                a.push('rapid 1')
                Time.sleep(500);
                a.push('rapid 2')
                Time.sleep(500);
                a.push('rapid 3')
                Time.sleep(500);
                a.push('rapid 4')
                done()
            }
            var isDone = false
            function done() {
                if (a.length == 6) {
                    event.putString("test", JSON.stringify(a))
                    event.putDouble("time", Time.time() - start)
                    isDone = true
                }
            }
            function runAsync(fn) {
                JavaWrapper.methodToJavaAsync(fn).run()
            }
            runAsync(long)
            while (a.length === 0) {
                JavaWrapper.deferCurrentTask()
            }
            runAsync(rapid)
            while (!isDone) {
                JavaWrapper.deferCurrentTask()
            }
            """;

    @Test
    public void test3() throws InterruptedException {
        EventCustom custom = runTestScript(TEST_SCRIPT_3, 7000);
        System.out.println("Time: " + custom.getDouble("time"));
        assertEquals("[\"long started\",\"rapid 1\",\"rapid 2\",\"rapid 3\",\"rapid 4\",\"long finished\"]", custom.getString("test"));
        assertTrue(custom.getDouble("time") > 5000);
        assertTrue(custom.getDouble("time") < 7000);
    }

}
