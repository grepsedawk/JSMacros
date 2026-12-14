// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.core.library;

import org.junit.jupiter.api.Test;
import xyz.wagyourtail.jsmacros.core.Core;
import xyz.wagyourtail.jsmacros.core.language.BaseLanguage;
import xyz.wagyourtail.jsmacros.core.language.BaseScriptContext;
import xyz.wagyourtail.jsmacros.graal.language.impl.GraalLanguageDefinition;
import xyz.wagyourtail.jsmacros.graal.language.impl.GraalScriptContext;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LibraryRegistrationTest {
    @Test
    void failedBatchPreservesAllPreviousRegistrations() {
        var registry = new LibraryRegistry(null);
        registry.addLibraries(List.of(Shared.class, PerRun.class, PerLang.class, PerRunLang.class));
        var shared = Map.copyOf(registry.libraries);
        var perRun = Map.copyOf(registry.perExec);
        var perLang = Map.copyOf(registry.perLanguage.get(GraalLanguageDefinition.class));
        var perRunLang = Map.copyOf(registry.perExecLanguage.get(GraalLanguageDefinition.class));

        assertThrows(RuntimeException.class, () -> registry.addLibraries(List.of(
                ReplacementShared.class, ReplacementPerRun.class, ReplacementPerLang.class,
                ReplacementPerRunLang.class, Broken.class)));

        assertEquals(shared, registry.libraries);
        assertEquals(perRun, registry.perExec);
        assertEquals(perLang, registry.perLanguage.get(GraalLanguageDefinition.class));
        assertEquals(perRunLang, registry.perExecLanguage.get(GraalLanguageDefinition.class));
    }

    @Test
    void failureOnSecondLanguageDoesNotLeavePartialRegistrations() {
        var registry = new LibraryRegistry(null);
        assertThrows(RuntimeException.class, () -> registry.addLibraries(List.of(PartlyBroken.class)));
        assertTrue(registry.perLanguage.isEmpty());
        assertTrue(registry.libraries.isEmpty());
    }

    @Test
    void successfulBatchReplacesLibrariesAndPreservesUnrelatedEntries() {
        var registry = new LibraryRegistry(null);
        registry.addLibraries(List.of(Shared.class, PerRun.class, PerLang.class, PerRunLang.class));
        var perRun = Map.copyOf(registry.perExec);
        registry.addLibraries(List.of(ReplacementShared.class, ReplacementPerLang.class));
        assertInstanceOf(ReplacementShared.class, registry.libraries.get(Shared.class.getAnnotation(Library.class)));
        assertInstanceOf(ReplacementPerLang.class, registry.perLanguage.get(GraalLanguageDefinition.class)
                .get(PerLang.class.getAnnotation(Library.class)));
        assertEquals(perRun, registry.perExec);
        assertEquals(PerRunLang.class, registry.perExecLanguage.get(GraalLanguageDefinition.class)
                .get(PerRunLang.class.getAnnotation(Library.class)));
    }

    @Library("shared")
    public static class Shared extends BaseLibrary {
        public Shared(Core<?, ?> core) { super(core); }
    }

    @Library("shared")
    public static class ReplacementShared extends Shared {
        public ReplacementShared(Core<?, ?> core) { super(core); }
    }

    @Library("perRun")
    public static class PerRun extends PerExecLibrary {
        public PerRun(BaseScriptContext<?> context) { super(context); }
    }

    @Library("perRun")
    public static class ReplacementPerRun extends PerRun {
        public ReplacementPerRun(BaseScriptContext<?> context) { super(context); }
    }

    @Library(value = "perLang", languages = GraalLanguageDefinition.class)
    public static class PerLang extends PerLanguageLibrary {
        public PerLang(Core<?, ?> core, Class<? extends BaseLanguage<?, ?>> language) { super(core, language); }
    }

    @Library(value = "perLang", languages = GraalLanguageDefinition.class)
    public static class ReplacementPerLang extends PerLang {
        public ReplacementPerLang(Core<?, ?> core, Class<? extends BaseLanguage<?, ?>> language) { super(core, language); }
    }

    @Library(value = "perRunLang", languages = GraalLanguageDefinition.class)
    public static class PerRunLang extends PerExecLanguageLibrary<org.graalvm.polyglot.Context, GraalScriptContext> {
        public PerRunLang(GraalScriptContext context, Class<GraalLanguageDefinition> language) { super(context, language); }
    }

    @Library(value = "perRunLang", languages = GraalLanguageDefinition.class)
    public static class ReplacementPerRunLang extends PerRunLang {
        public ReplacementPerRunLang(GraalScriptContext context, Class<GraalLanguageDefinition> language) { super(context, language); }
    }

    @Library("broken")
    public static class Broken extends BaseLibrary {
        public Broken(Core<?, ?> core) {
            super(core);
            throw new IllegalStateException("Constructor failed");
        }
    }

    public static class OtherLanguage extends GraalLanguageDefinition {
        public OtherLanguage() { super(null, null); }
    }

    @Library(value = "partial", languages = {GraalLanguageDefinition.class, OtherLanguage.class})
    public static class PartlyBroken extends PerLanguageLibrary {
        public PartlyBroken(Core<?, ?> core, Class<? extends BaseLanguage<?, ?>> language) {
            super(core, language);
            if (language == OtherLanguage.class) throw new IllegalStateException("Second constructor failed");
        }
    }
}
