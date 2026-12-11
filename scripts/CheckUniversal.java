// SPDX-License-Identifier: MIT
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.impl.launch.knot.Knot;

import java.net.URL;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.jar.JarInputStream;

public class CheckUniversal {
    public static void main(String[] args) throws Exception {
        String version = args[1];
        String implementation = "jsmacros_mc" + args[2].replace(".", "");
        ClassLoader loader = new Knot(EnvType.CLIENT).init(new String[]{
            "--gameDir", args[0], "--version", version, "--accessToken", "0"
        });
        FabricLoader fabric = FabricLoader.getInstance();
        String actual = fabric.getModContainer("minecraft").orElseThrow().getMetadata().getVersion().getFriendlyString();
        List<String> selected = fabric.getAllMods().stream()
            .filter(mod -> mod.getMetadata().getProvides().contains("jsmacros_impl"))
            .map(mod -> mod.getMetadata().getId()).toList();
        if (!version.equals(actual) || !selected.equals(List.of(implementation))) {
            throw new AssertionError("Expected " + implementation + " on " + version + ", got " + selected + " on " + actual);
        }
        for (String key : List.of("main", "client")) {
            var entries = fabric.getEntrypointContainers(key, Object.class).stream()
                .filter(entry -> entry.getProvider().getMetadata().getId().startsWith("jsmacros")).toList();
            if (entries.size() != 1 || !implementation.equals(entries.getFirst().getProvider().getMetadata().getId())) {
                throw new AssertionError("Unexpected " + key + " entrypoints: " + entries);
            }
            entries.getFirst().getEntrypoint();
        }
        checkScreen(loader, "AbstractContainerScreen", "beforeMouseClick", "onDrawSlot", "jsmacros_getSlotUnder");
        checkScreen(loader, "CreativeModeInventoryScreen", "beforeMouseClick");
        Class<?> extension = loader.loadClass("xyz.wagyourtail.jsmacros.core.extensions.Extension");
        Class<?> owner = loader.loadClass("xyz.wagyourtail.jsmacros.core.extensions.ExtensionLoader");
        var resources = (Set<?>) extension.getMethod("getDependenciesInternal", Class.class, String.class)
            .invoke(null, owner, "jsmacros.extension.json");
        if (resources.size() < 2) throw new AssertionError("Missing bundled extensions: " + resources);
        for (Object resource : resources) {
            try (var jar = new JarInputStream(((URL) resource).openStream())) {
                if (jar.getNextJarEntry() == null) throw new AssertionError("Empty extension: " + resource);
            }
        }
        System.out.println("Verified " + implementation + " on Minecraft " + actual);
    }

    private static void checkScreen(ClassLoader loader, String screen, String... hooks) throws ClassNotFoundException {
        Class<?> target = loader.loadClass("net.minecraft.client.gui.screens.inventory." + screen);
        var methods = Arrays.stream(target.getDeclaredMethods()).map(method -> method.getName()).toList();
        for (String hook : hooks) {
            if (methods.stream().noneMatch(name -> name.contains(hook))) {
                throw new AssertionError("Missing " + hook + " on " + screen);
            }
        }
    }
}
