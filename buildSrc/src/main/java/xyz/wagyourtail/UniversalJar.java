// SPDX-License-Identifier: MIT
package xyz.wagyourtail;

import groovy.json.JsonOutput;
import groovy.json.JsonSlurper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public final class UniversalJar {
    private static final String DEPENDENCIES = "META-INF/jars/";

    private UniversalJar() {
    }

    public static void assemble(Map<String, File> inputs, Map<String, List<String>> minecraftVersions,
                                String version, File output) throws IOException {
        require(inputs != null && !inputs.isEmpty(), "No profile inputs supplied");
        require(minecraftVersions != null && inputs.keySet().equals(minecraftVersions.keySet()),
                "Input profiles and Minecraft version profiles must match");
        require(version != null && !version.isBlank() && !version.contains("${"), "Missing release version");
        require(output != null, "Missing output file");
        Path destination = output.toPath().toAbsolutePath().normalize();
        Map<String, Map<String, byte[]>> profiles = new TreeMap<>();
        Map<String, Map<String, Object>> metadata = new TreeMap<>();
        Set<String> ids = new HashSet<>();
        Set<String> supported = new HashSet<>();
        List<String> allVersions = new ArrayList<>();
        List<Object> loaderPredicates = new ArrayList<>();
        Object modmenu = null;
        for (String profile : new TreeMap<>(inputs).keySet()) {
            require(profile.matches("[0-9]+(?:\\.[0-9]+)+"), "Invalid profile name: " + profile);
            require(ids.add(implementationId(profile)), "Profile IDs collide: " + profile);
            List<String> versions = minecraftVersions.get(profile);
            require(versions != null && !versions.isEmpty(), "Missing Minecraft versions: " + profile);
            for (String minecraft : versions) {
                require(minecraft != null && minecraft.matches("[0-9]+(?:\\.[0-9]+)+"),
                        "Minecraft versions must be exact releases: " + minecraft);
                require(supported.add(minecraft), "Overlapping Minecraft version: " + minecraft);
                allVersions.add(minecraft);
            }
            File file = inputs.get(profile);
            require(file != null && file.isFile(), "Missing input for " + profile + ": " + file);
            Path input = file.toPath().toRealPath();
            require(!input.equals(destination) && (!Files.exists(destination) || !Files.isSameFile(input, destination)),
                    "Output must not overwrite an input: " + input);
            Map<String, byte[]> entries = unzip(Files.readAllBytes(input));
            require(entries.containsKey("fabric.mod.json"), "Missing fabric.mod.json: " + input);
            Map<String, Object> mod = object(new JsonSlurper().parseText(text(entries.get("fabric.mod.json"))));
            require("jsmacros".equals(mod.get("id")), "Expected JsMacros input: " + input);
            require(version.equals(mod.get("version")), "Wrong release version in " + input + ": " + mod.get("version"));
            Map<String, Object> depends = object(mod.get("depends"));
            Object minecraft = depends.get("minecraft");
            require(versions.equals(minecraft instanceof String ? List.of(minecraft) : minecraft),
                    "Wrong Minecraft predicates for " + profile + ": " + minecraft);
            Object loader = depends.get("fabricloader");
            require(loader instanceof String && ((String) loader).matches(">=[0-9]+(?:\\.[0-9]+)+(?:[-+][A-Za-z0-9.-]+)?"),
                    "Expected a Fabric Loader floor for " + profile + ": " + loader);
            if (!loaderPredicates.contains(loader)) loaderPredicates.add(loader);
            Map<String, Object> entrypoints = object(mod.get("entrypoints"));
            for (String key : List.of("main", "client", "modmenu")) {
                require(entrypoints.get(key) instanceof List<?> list && !list.isEmpty(),
                        "Missing " + key + " entrypoint: " + profile);
            }
            if (modmenu == null) modmenu = entrypoints.get("modmenu");
            require(modmenu.equals(entrypoints.get("modmenu")), "Mod Menu entrypoints differ: " + profile);
            profiles.put(profile, entries);
            metadata.put(profile, mod);
        }

        Map<String, byte[]> outerEntries = new TreeMap<>();
        Map<String, Object> first = metadata.values().iterator().next();
        Map<String, Object> outer = new LinkedHashMap<>();
        for (String key : List.of("schemaVersion", "id", "version", "name", "description", "authors", "contributors",
                "contact", "license", "icon", "environment", "custom")) {
            if (first.containsKey(key)) outer.put(key, first.get(key));
        }
        outer.put("entrypoints", Map.of("modmenu", modmenu));
        outer.put("depends", Map.of("fabricloader", loaderPredicates, "minecraft", allVersions, "jsmacros_impl", "*"));
        Map<String, byte[]> firstEntries = profiles.values().iterator().next();
        copyIcons(first.get("icon"), firstEntries, outerEntries);
        for (String name : List.of("LICENSE", "LICENSE.txt", "LICENSE_jsmacros")) {
            if (firstEntries.containsKey(name)) outerEntries.put(name, firstEntries.get(name));
        }
        Set<String> commonJars = new HashSet<>();
        for (var entry : firstEntries.entrySet()) {
            String name = entry.getKey();
            if (name.startsWith(DEPENDENCIES) && name.endsWith(".jar")
                    && profiles.values().stream().allMatch(jar -> Arrays.equals(entry.getValue(), jar.get(name)))
                    && metadata.values().stream().allMatch(mod -> nestedJars(mod).contains(Map.of("file", name)))) {
                commonJars.add(name);
                outerEntries.put(name, entry.getValue());
            }
        }
        List<Map<String, String>> nested = new ArrayList<>();
        commonJars.stream().sorted().forEach(name -> nested.add(Map.of("file", name)));
        for (String profile : profiles.keySet()) {
            Map<String, Object> mod = metadata.get(profile);
            mod.put("id", implementationId(profile));
            Object previous = mod.get("provides");
            require(previous == null || previous instanceof List<?>, "Invalid provides list: " + profile);
            List<Object> provides = previous == null ? new ArrayList<>() : new ArrayList<>((List<?>) previous);
            require(!provides.contains("jsmacros"), "Implementation must not provide the outer mod ID");
            if (!provides.contains("jsmacros_impl")) provides.add("jsmacros_impl");
            mod.put("provides", provides);
            object(mod.get("entrypoints")).remove("modmenu");
            Map<String, Object> custom = mod.containsKey("custom") ? new LinkedHashMap<>(object(mod.get("custom"))) : new LinkedHashMap<>();
            Map<String, Object> menu = custom.containsKey("modmenu") ? new LinkedHashMap<>(object(custom.get("modmenu"))) : new LinkedHashMap<>();
            menu.put("parent", "jsmacros");
            menu.put("badges", List.of("library"));
            custom.put("modmenu", menu);
            mod.put("custom", custom);
            Map<String, byte[]> entries = profiles.get(profile);
            commonJars.forEach(entries::remove);
            mod.put("jars", nestedJars(mod).stream().filter(declaration -> !commonJars.contains(declaration.get("file"))).toList());
            entries.keySet().removeIf(UniversalJar::signature);
            entries.put("fabric.mod.json", json(mod));
            String name = "META-INF/jars/jsmacros-" + profile + ".jar";
            outerEntries.put(name, zip(entries));
            nested.add(Map.of("file", name));
        }
        outer.put("jars", nested);
        outerEntries.put("fabric.mod.json", json(outer));
        byte[] result = zip(outerEntries);
        Files.createDirectories(destination.getParent());
        Path temporary = Files.createTempFile(destination.getParent(), ".jsmacros-universal-", ".jar");
        try {
            Files.write(temporary, result);
            Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static String implementationId(String profile) {
        return "jsmacros_mc" + profile.replace(".", "");
    }

    private static void copyIcons(Object icon, Map<String, byte[]> source, Map<String, byte[]> target) {
        if (icon == null) return;
        if (icon instanceof String name) {
            require(!name.endsWith(".class") && !name.equals("fabric.mod.json") && !name.startsWith("META-INF/"),
                    "Invalid icon path: " + name);
            require(source.containsKey(name), "Missing icon: " + name);
            target.put(name, source.get(name));
        } else {
            object(icon).values().forEach(value -> copyIcons(value, source, target));
        }
    }

    private static List<Map<String, Object>> nestedJars(Map<String, Object> mod) {
        Object declarations = mod.get("jars");
        require(declarations == null || declarations instanceof List<?>, "Invalid nested JAR declarations");
        if (declarations == null) return List.of();
        return ((List<?>) declarations).stream().map(UniversalJar::object).toList();
    }

    static boolean signature(String name) {
        String upper = name.toUpperCase(Locale.ROOT);
        return upper.startsWith("META-INF/") && !upper.substring(9).contains("/")
                && (upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC"));
    }

    static Map<String, byte[]> unzip(byte[] contents) throws IOException {
        Map<String, byte[]> result = new TreeMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(contents))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                require(!name.startsWith("/") && !name.contains("\\") && Arrays.stream(name.split("/", -1))
                        .noneMatch(part -> part.equals("..") || part.equals(".") || part.isEmpty()), "Invalid ZIP path: " + name);
                require(result.putIfAbsent(name, zip.readAllBytes()) == null, "Duplicate ZIP entry: " + name);
            }
        }
        return result;
    }

    static byte[] zip(Map<String, byte[]> entries) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (var entry : new TreeMap<>(entries).entrySet()) {
                ZipEntry file = new ZipEntry(entry.getKey());
                file.setTimeLocal(LocalDateTime.of(1980, 1, 1, 0, 0));
                zip.putNextEntry(file);
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    static byte[] json(Object value) {
        return JsonOutput.toJson(canonical(value)).getBytes(StandardCharsets.UTF_8);
    }

    private static Object canonical(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> sorted = new TreeMap<>();
            map.forEach((key, item) -> sorted.put((String) key, canonical(item)));
            return sorted;
        }
        if (value instanceof List<?> list) return list.stream().map(UniversalJar::canonical).toList();
        return value;
    }

    static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> object(Object value) {
        require(value instanceof Map<?, ?>, "Expected JSON object");
        return (Map<String, Object>) value;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
}
