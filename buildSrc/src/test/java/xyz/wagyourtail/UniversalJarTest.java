// SPDX-License-Identifier: MIT
package xyz.wagyourtail;

import groovy.json.JsonSlurper;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class UniversalJarTest {
    private static final String VERSION = "2.4.0";
    private static final String GRAAL = "META-INF/jars/jsmacros-graal-extension.jar";
    private static final String JS = "META-INF/jars/jsmacros-js-extension.jar";
    private static final String PRIVATE = "META-INF/jars/profile.jar";
    private static final Map<String, List<String>> VERSIONS = Map.of(
            "26.1", List.of("26.1", "26.1.1", "26.1.2"), "26.2", List.of("26.2"));

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Supply a scratch directory for test fixtures");
        Path directory = Files.createTempDirectory(Path.of(args[0]), "universal-jar-test-");
        try {
            nestedLibrary(directory);
            packaging(directory);
            validation(directory);
            System.out.println("UniversalJar behavioral tests passed");
        } finally {
            try (var files = Files.walk(directory)) {
                for (Path path : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }

    private static void nestedLibrary(Path directory) throws Exception {
        File source = directory.resolve("library.jar").toFile();
        File target = directory.resolve("nested/library.jar").toFile();
        Files.write(source.toPath(), UniversalJar.zip(Map.of("example.class", new byte[]{1}, "META-INF/TEST.SF", new byte[]{2})));
        NestedJar.wrap(source, "org_graalvm_js_js_language", "24.0.1", target);
        Map<String, byte[]> entries = UniversalJar.unzip(Files.readAllBytes(target.toPath()));
        equal("org_graalvm_js_js_language", metadata(entries).get("id"));
        equal("24.0.1", metadata(entries).get("version"));
        check(entries.containsKey("example.class") && !entries.containsKey("META-INF/TEST.SF"), "Nested library content or signatures incorrect");
        byte[] first = Files.readAllBytes(target.toPath());
        NestedJar.wrap(source, "org_graalvm_js_js_language", "24.0.1", target);
        check(Arrays.equals(first, Files.readAllBytes(target.toPath())), "Nested library is not reproducible");
        reject(() -> NestedJar.wrap(source, "Invalid.ID", "24.0.1", target), "Invalid Fabric mod ID");
        reject(() -> NestedJar.wrap(target, "org_graalvm_js_js_language", "24.0.1", source), "Already a Fabric mod");
    }

    private static void packaging(Path directory) throws Exception {
        Map<String, File> inputs = inputs(directory);
        File output = directory.resolve("universal.jar").toFile();
        UniversalJar.assemble(inputs, VERSIONS, VERSION, output);
        byte[] first = Files.readAllBytes(output.toPath());
        Map<String, byte[]> outer = UniversalJar.unzip(first);
        Map<String, Object> metadata = metadata(outer);
        equal("jsmacros", metadata.get("id"));
        equal(VERSION, metadata.get("version"));
        equal(Map.of("modmenu", List.of("example.Menu")), metadata.get("entrypoints"));
        check(!metadata.containsKey("mixins") && !metadata.containsKey("accessWidener"), "Outer owns implementation metadata");
        Map<String, Object> depends = UniversalJar.object(metadata.get("depends"));
        equal("*", depends.get("jsmacros_impl"));
        equal(List.of(">=0.18.4", ">=0.19.0"), depends.get("fabricloader"));
        equal(List.of("26.1", "26.1.1", "26.1.2", "26.2"), depends.get("minecraft"));
        check(outer.containsKey(GRAAL) && outer.containsKey(JS), "Shared extensions were not hoisted");
        check(!outer.containsKey(PRIVATE), "Different dependencies were hoisted");
        check(outer.keySet().stream().noneMatch(name -> name.endsWith(".class")), "Outer contains duplicate classes");
        check(outer.containsKey("assets/jsmacros/icon.png"), "Outer icon missing");
        equal(Map.of("16", "assets/jsmacros/icon.png"), metadata.get("icon"));
        equal(Map.of("modmenu", Map.of("links", Map.of("test", "https://example.invalid"))), metadata.get("custom"));
        List<?> jars = (List<?>) metadata.get("jars");
        equal(5, jars.size());
        for (String profile : List.of("26.1", "26.2")) {
            String name = "META-INF/jars/jsmacros-" + profile + ".jar";
            check(jars.contains(Map.of("file", name)), "Missing nested implementation declaration");
            Map<String, byte[]> nested = UniversalJar.unzip(outer.get(name));
            Map<String, Object> mod = metadata(nested);
            equal("jsmacros_mc" + profile.replace(".", ""), mod.get("id"));
            equal(List.of("jsmacros_impl"), mod.get("provides"));
            equal(VERSIONS.get(profile), UniversalJar.object(mod.get("depends")).get("minecraft"));
            equal(profile.equals("26.1") ? ">=0.18.4" : ">=0.19.0", UniversalJar.object(mod.get("depends")).get("fabricloader"));
            equal(Map.of("main", List.of("example.Main"), "client", List.of("example.Main")), mod.get("entrypoints"));
            equal(List.of("example.mixins.json"), mod.get("mixins"));
            equal("example.accesswidener", mod.get("accessWidener"));
            equal(List.of(Map.of("file", PRIVATE)), mod.get("jars"));
            check(!nested.containsKey("META-INF/jars/fabric-module.jar"), "Shared Fabric module remains duplicated");
            check(nested.containsKey("example/Main.class") && nested.containsKey("example/Menu.class"), "Implementation classes missing");
            check(!nested.containsKey(GRAAL) && !nested.containsKey(JS), "Shared extension remains duplicated");
            check(nested.containsKey(PRIVATE), "Profile-specific dependency missing");
            check(!nested.containsKey("META-INF/TEST.SF") && !nested.containsKey("META-INF/TEST.RSA"), "Stale signatures remain");
            Map<String, Object> custom = UniversalJar.object(mod.get("custom"));
            equal("jsmacros", UniversalJar.object(custom.get("modmenu")).get("parent"));
            equal(List.of("library"), UniversalJar.object(custom.get("modmenu")).get("badges"));
        }
        for (String minecraft : List.of("26.1", "26.1.1", "26.1.2", "26.2", "26.3")) {
            List<Map<String, byte[]>> active = new ArrayList<>();
            for (Object declaration : jars) {
                String name = (String) UniversalJar.object(declaration).get("file");
                Map<String, byte[]> nested = UniversalJar.unzip(outer.get(name));
                if (!name.startsWith("META-INF/jars/jsmacros-26")) continue;
                List<?> supported = (List<?>) UniversalJar.object(metadata(nested).get("depends")).get("minecraft");
                if (supported.contains(minecraft)) active.add(nested);
            }
            equal(minecraft.equals("26.3") ? 0 : 1, active.size());
            equal(minecraft.equals("26.3") ? 0L : 1L,
                    active.stream().filter(jar -> jar.containsKey("example/Main.class")).count());
        }
        Map<String, File> reversed = new LinkedHashMap<>();
        reversed.put("26.2", inputs.get("26.2"));
        reversed.put("26.1", inputs.get("26.1"));
        UniversalJar.assemble(reversed, VERSIONS, VERSION, output);
        check(Arrays.equals(first, Files.readAllBytes(output.toPath())), "Output depends on map insertion order");
        for (var input : inputs.entrySet()) {
            Map<String, byte[]> original = UniversalJar.unzip(Files.readAllBytes(input.getValue().toPath()));
            equal("jsmacros", metadata(original).get("id"));
            check(original.containsKey(GRAAL), "Input was modified");
        }
    }

    private static void validation(Path directory) throws Exception {
        Map<String, File> inputs = inputs(directory);
        File output = directory.resolve("invalid.jar").toFile();
        Files.writeString(output.toPath(), "existing output");
        reject(() -> UniversalJar.assemble(Map.of(), Map.of(), VERSION, output), "No profile inputs");
        reject(() -> UniversalJar.assemble(inputs, Map.of("26.1", VERSIONS.get("26.1")), VERSION, output), "must match");
        reject(() -> UniversalJar.assemble(inputs, VERSIONS, "2.3.0", output), "Wrong release version");
        reject(() -> UniversalJar.assemble(inputs, VERSIONS, VERSION, inputs.get("26.1")), "overwrite an input");
        reject(() -> UniversalJar.assemble(inputs, Map.of("26.1", List.of("26.1"), "26.2", List.of("26.2")), VERSION, output), "Wrong Minecraft predicates");
        reject(() -> UniversalJar.assemble(inputs, Map.of("26.1", VERSIONS.get("26.1"), "26.2", List.of("26.1")), VERSION, output), "Overlapping");
        reject(() -> UniversalJar.assemble(inputs, Map.of("26.1", List.of(">=26.1"), "26.2", List.of("26.2")), VERSION, output), "exact releases");
        Map<String, File> missing = new TreeMap<>(inputs);
        missing.put("26.2", directory.resolve("missing.jar").toFile());
        reject(() -> UniversalJar.assemble(missing, VERSIONS, VERSION, output), "Missing input");
        mutate(inputs.get("26.2"), mod -> mod.put("id", "different"));
        reject(() -> UniversalJar.assemble(inputs, VERSIONS, VERSION, output), "Expected JsMacros");
        Map<String, File> current = inputs(directory);
        mutate(current.get("26.2"), mod -> UniversalJar.object(mod.get("entrypoints")).put("modmenu", List.of("different.Menu")));
        reject(() -> UniversalJar.assemble(current, VERSIONS, VERSION, output), "Mod Menu entrypoints differ");
        Map<String, File> noMain = inputs(directory);
        mutate(noMain.get("26.2"), mod -> UniversalJar.object(mod.get("entrypoints")).remove("main"));
        reject(() -> UniversalJar.assemble(noMain, VERSIONS, VERSION, output), "Missing main");
        Map<String, File> alias = inputs(directory);
        mutate(alias.get("26.2"), mod -> mod.put("provides", List.of("jsmacros")));
        reject(() -> UniversalJar.assemble(alias, VERSIONS, VERSION, output), "outer mod ID");
        Map<String, File> loader = inputs(directory);
        mutate(loader.get("26.2"), mod -> UniversalJar.object(mod.get("depends")).put("fabricloader", "*"));
        reject(() -> UniversalJar.assemble(loader, VERSIONS, VERSION, output), "Fabric Loader floor");
        Map<String, File> icon = inputs(directory);
        mutate(icon.get("26.1"), mod -> mod.put("icon", "missing.png"));
        reject(() -> UniversalJar.assemble(icon, VERSIONS, VERSION, output), "Missing icon");
        Map<String, File> absentMetadata = inputs(directory);
        Map<String, byte[]> contents = UniversalJar.unzip(Files.readAllBytes(absentMetadata.get("26.2").toPath()));
        contents.remove("fabric.mod.json");
        Files.write(absentMetadata.get("26.2").toPath(), UniversalJar.zip(contents));
        reject(() -> UniversalJar.assemble(absentMetadata, VERSIONS, VERSION, output), "Missing fabric.mod.json");
        Map<String, File> collisionInputs = inputs(directory);
        Map<String, File> collision = Map.of("2.61", collisionInputs.get("26.1"), "26.1", collisionInputs.get("26.2"));
        Map<String, List<String>> collisionVersions = Map.of("2.61", VERSIONS.get("26.1"), "26.1", VERSIONS.get("26.2"));
        reject(() -> UniversalJar.assemble(collision, collisionVersions, VERSION, output), "Profile IDs collide");
        equal("existing output", Files.readString(output.toPath()));
    }

    private static Map<String, File> inputs(Path directory) throws IOException {
        Map<String, File> inputs = new TreeMap<>();
        for (String profile : List.of("26.1", "26.2")) {
            Map<String, byte[]> entries = new TreeMap<>();
            Map<String, Object> mod = new LinkedHashMap<>();
            mod.put("schemaVersion", 1);
            mod.put("id", "jsmacros");
            mod.put("version", VERSION);
            mod.put("environment", "*");
            mod.put("icon", Map.of("16", "assets/jsmacros/icon.png"));
            mod.put("entrypoints", Map.of("main", List.of("example.Main"), "client", List.of("example.Main"), "modmenu", List.of("example.Menu")));
            mod.put("depends", Map.of("minecraft", VERSIONS.get(profile), "fabricloader", profile.equals("26.1") ? ">=0.18.4" : ">=0.19.0"));
            mod.put("mixins", List.of("example.mixins.json"));
            mod.put("accessWidener", "example.accesswidener");
            mod.put("jars", List.of(Map.of("file", "META-INF/jars/fabric-module.jar"), Map.of("file", GRAAL), Map.of("file", JS), Map.of("file", PRIVATE)));
            mod.put("custom", Map.of("modmenu", Map.of("links", Map.of("test", "https://example.invalid"))));
            entries.put("fabric.mod.json", UniversalJar.json(mod));
            entries.put("example/Main.class", profile.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            entries.put("example/Menu.class", new byte[]{1});
            entries.put("assets/jsmacros/icon.png", new byte[]{2});
            entries.put("example.mixins.json", UniversalJar.json(Map.of("package", "example")));
            entries.put("example.accesswidener", new byte[]{3});
            entries.put("META-INF/jars/fabric-module.jar", UniversalJar.zip(Map.of("fabric.mod.json", UniversalJar.json(Map.of("id", "fabric-module")))));
            entries.put(GRAAL, UniversalJar.zip(Map.of("graal/Extension.class", new byte[]{4})));
            entries.put(JS, UniversalJar.zip(Map.of("js/Extension.class", new byte[]{5})));
            entries.put(PRIVATE, UniversalJar.zip(Map.of("profile.txt", profile.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
            entries.put("META-INF/TEST.SF", new byte[]{6});
            entries.put("META-INF/TEST.RSA", new byte[]{7});
            File input = directory.resolve(profile + ".jar").toFile();
            Files.write(input.toPath(), UniversalJar.zip(entries));
            inputs.put(profile, input);
        }
        return inputs;
    }

    private static void mutate(File file, java.util.function.Consumer<Map<String, Object>> change) throws IOException {
        Map<String, byte[]> entries = UniversalJar.unzip(Files.readAllBytes(file.toPath()));
        Map<String, Object> mod = metadata(entries);
        change.accept(mod);
        entries.put("fabric.mod.json", UniversalJar.json(mod));
        Files.write(file.toPath(), UniversalJar.zip(entries));
    }

    private static Map<String, Object> metadata(Map<String, byte[]> entries) {
        return UniversalJar.object(new JsonSlurper().parseText(UniversalJar.text(entries.get("fabric.mod.json"))));
    }

    private static void equal(Object expected, Object actual) {
        check(java.util.Objects.equals(expected, actual), "Expected " + expected + ", got " + actual);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void reject(CheckedRunnable action, String message) throws Exception {
        try {
            action.run();
            throw new AssertionError("Expected rejection containing: " + message);
        } catch (IllegalArgumentException exception) {
            check(exception.getMessage().contains(message), "Unexpected rejection: " + exception.getMessage());
        }
    }

    @FunctionalInterface
    private interface CheckedRunnable {
        void run() throws Exception;
    }
}
