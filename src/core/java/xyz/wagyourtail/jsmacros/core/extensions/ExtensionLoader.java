package xyz.wagyourtail.jsmacros.core.extensions;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import org.jetbrains.annotations.Nullable;
import xyz.wagyourtail.Pair;
import xyz.wagyourtail.jsmacros.core.Core;

import java.io.File;
import java.util.*;
import java.util.stream.Collectors;

public class ExtensionLoader {
    private final Set<Extension> extensions = new HashSet<>();
    private final Set<LanguageExtension> languageExtensions = new HashSet<>();
    private final Set<LibraryExtension> libraryExtensions = new HashSet<>();

    private final Core<?, ?> core;

    private boolean loading;
    private volatile boolean loadingDone;
    private volatile IllegalStateException loadingFailure;

    public ExtensionLoader(Core<?, ?> core) {
        this.core = core;
    }

    public boolean isExtensionLoaded(String name) {
        if (notLoaded()) {
            loadExtensions();
        }
        return extensions.stream().anyMatch(e -> e.getExtensionName().equals(name));
    }

    public boolean notLoaded() {
        if (!loadingDone) {
            return true;
        }
        if (loadingFailure != null) {
            throw loadingFailure;
        }
        return false;
    }

    public LanguageExtension getHighestPriorityExtension() {
        if (notLoaded()) {
            loadExtensions();
        }
        return languageExtensions.stream().max(Comparator.comparingInt(LanguageExtension::getPriority)).orElse(null);
    }

    public Set<Extension> getAllExtensions() {
        if (notLoaded()) {
            loadExtensions();
        }
        return extensions;
    }

    public Set<LanguageExtension> getAllLanguageExtensions() {
        if (notLoaded()) {
            loadExtensions();
        }
        return languageExtensions;
    }

    public Set<LibraryExtension> getAllLibraryExtensions() {
        if (notLoaded()) {
            loadExtensions();
        }
        return libraryExtensions;
    }

    public @Nullable LanguageExtension getExtensionForFile(File file) {
        if (notLoaded()) {
            loadExtensions();
        }
        List<Pair<LanguageExtension.ExtMatch, LanguageExtension>> extensions = this.languageExtensions.stream().map(e -> new Pair<>(e.extensionMatch(file), e)).filter(p -> p.getT().isMatch()).collect(Collectors.toList());
        if (extensions.size() > 1) {
            List<Pair<LanguageExtension.ExtMatch, LanguageExtension>> extensionsByName = extensions.stream().filter(p -> p.getT() == LanguageExtension.ExtMatch.MATCH_WITH_NAME).collect(Collectors.toList());
            if (!extensionsByName.isEmpty()) {
                extensionsByName.sort(Comparator.comparingInt(e -> -e.getU().getPriority()));
                return extensionsByName.get(0).getU();
            }
        }
        if (!extensions.isEmpty()) {
            extensions.sort(Comparator.comparingInt(e -> -e.getU().getPriority()));
            return extensions.get(0).getU();
        }
        return null;
    }

    public Extension getExtensionForName(String extName) {
        if (notLoaded()) {
            loadExtensions();
        }
        return extensions.stream().filter(e -> e.getExtensionName().equals(extName)).findFirst().orElse(null);
    }

    public void loadExtensions() {
        loadExtensions(this::loadEntrypointExtensions);
    }

    public synchronized void loadExtensions(java.util.function.Supplier<? extends Collection<? extends Extension>> discover) {
        if (loadingFailure != null) throw loadingFailure;
        if (loading || loadingDone) return;
        loading = true;
        try {
            extensions.addAll(dedupeByName(discover.get()));
            for (String required : List.of("graal", "graaljs")) {
                if (extensions.stream().noneMatch(extension -> extension.getExtensionName().equals(required))) {
                    throw new IllegalStateException("Missing required JsMacros provider: " + required);
                }
            }
            initializeExtensions();
        } catch (RuntimeException | Error e) {
            loadingFailure = new IllegalStateException("JsMacros extension loading failed", e);
            throw loadingFailure;
        } finally {
            loadingDone = true;
            loading = false;
        }
    }

    private void initializeExtensions() {
        for (var iterator = extensions.iterator(); iterator.hasNext();) {
            Extension extension = iterator.next();
            try {
                extension.init(core);
                if (extension instanceof LibraryExtension libExt) {
                    core.libraryRegistry.addLibraries(libExt.getLibraries());
                    libraryExtensions.add(libExt);
                }
                if (extension instanceof LanguageExtension langExt) {
                    languageExtensions.add(langExt);
                }
            } catch (Exception | LinkageError e) {
                if (extension.getExtensionName().equals("graal") || extension.getExtensionName().equals("graaljs")) {
                    throw new IllegalStateException("Failed to initialize required JsMacros provider: " + extension.getExtensionName(), e);
                }
                iterator.remove();
                System.err.println("Failed to initialize JsMacros provider: " + extension.getExtensionName());
                e.printStackTrace();
            }
        }
    }

    public boolean isGuestObject(Object obj) {
        if (notLoaded()) {
            loadExtensions();
        }
        return languageExtensions.stream().anyMatch(e -> e.isGuestObject(obj));
    }

    static List<Extension> dedupeByName(Collection<? extends Extension> discovered) {
        Map<String, Extension> byName = new LinkedHashMap<>();
        for (Extension ext : discovered) {
            if (byName.putIfAbsent(ext.getExtensionName(), ext) != null) {
                System.out.println("Skipping duplicate extension: " + ext.getExtensionName());
            }
        }
        return new ArrayList<>(byName.values());
    }

    private List<Extension> loadEntrypointExtensions() {
        List<Extension> result = new ArrayList<>();
        for (EntrypointContainer<Extension> container :
                FabricLoader.getInstance().getEntrypointContainers("jsmacros", Extension.class)) {
            try {
                result.add(container.getEntrypoint());
            } catch (Exception | LinkageError e) {
                String provider = container.getProvider().getMetadata().getId();
                if (provider.equals("jsmacros")) {
                    throw new IllegalStateException("Failed to load required JsMacros extension entrypoint", e);
                }
                System.err.println("Failed to load jsmacros extension entrypoint from " + provider);
                e.printStackTrace();
            }
        }
        return result;
    }

}
