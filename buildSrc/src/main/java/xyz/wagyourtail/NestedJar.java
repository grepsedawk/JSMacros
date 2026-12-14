// SPDX-License-Identifier: MIT
package xyz.wagyourtail;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Map;

public final class NestedJar {
    private NestedJar() {
    }

    public static void wrap(File source, String id, String version, File target) throws IOException {
        if (!id.matches("[a-z][a-z0-9_-]{1,63}")) throw new IllegalArgumentException("Invalid Fabric mod ID: " + id);
        Map<String, byte[]> entries = UniversalJar.unzip(Files.readAllBytes(source.toPath()));
        if (entries.containsKey("fabric.mod.json")) throw new IllegalArgumentException("Already a Fabric mod: " + source);
        entries.keySet().removeIf(UniversalJar::signature);
        entries.put("fabric.mod.json", UniversalJar.json(Map.of(
                "schemaVersion", 1, "id", id, "version", version, "name", id,
                "custom", Map.of("fabric-loom:generated", true))));
        Files.createDirectories(target.toPath().getParent());
        Files.write(target.toPath(), UniversalJar.zip(entries));
    }
}
