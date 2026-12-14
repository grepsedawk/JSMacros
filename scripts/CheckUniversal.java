// SPDX-License-Identifier: MIT
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.impl.launch.knot.Knot;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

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
        var providers = fabric.getEntrypoints("jsmacros", Object.class);
        var graal = providers.stream().filter(p -> p.getClass().getName().equals("xyz.wagyourtail.jsmacros.graal.GraalExtension"))
            .findFirst().orElseThrow();
        if (providers.stream().noneMatch(p -> p.getClass().getName().equals("xyz.wagyourtail.jsmacros.graal.js.JsExtension"))) {
            throw new AssertionError("Missing JsExtension jsmacros entrypoint");
        }
        var core = loader.loadClass("xyz.wagyourtail.jsmacros.core.Core");
        var language = graal.getClass().getMethod("getLanguage", core).invoke(graal, (Object) null);
        var engine = language.getClass().getField("engine").get(null);
        var languages = (Map<?, ?>) engine.getClass().getMethod("getLanguages").invoke(engine);
        boolean python = args.length > 3 && args[3].equals("jsmacros-python");
        if (engine.getClass().getClassLoader() != loader || !languages.containsKey("js") ||
            languages.containsKey("python") != python || fabric.isModLoaded("jsmacros-python") != python) {
            throw new AssertionError("Unexpected Graal languages: " + languages.keySet());
        }
        var build = language.getClass().getDeclaredMethod("buildContext", File.class, String.class, Map.class, Map.class, Map.class);
        build.setAccessible(true);
        for (String id : languages.containsKey("python") ? List.of("js", "python") : List.of("js")) {
            try (var context = (AutoCloseable) build.invoke(language, new File(args[0]), id, Map.of(), Map.of("answer", 42), Map.of())) {
                String script = id.equals("js") ? "answer === 42" : "import json\njson.loads('[42]')[0] == answer";
                var result = context.getClass().getMethod("eval", String.class, CharSequence.class).invoke(context, id, script);
                if (!Boolean.TRUE.equals(result.getClass().getMethod("asBoolean").invoke(result))) {
                    throw new AssertionError("Failed to evaluate " + id);
                }
                System.out.println("Verified " + id + " bindings");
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
