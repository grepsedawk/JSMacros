package xyz.wagyourtail.jsmacros.core.extensions;


import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import xyz.wagyourtail.jsmacros.core.Core;

import java.io.InputStreamReader;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

public interface Extension {

    String getExtensionName();

    /**
     * @return the *minimum* version of the jsMacros core that this extension is compatible with.
     * @since 1.9.0
     */
    default String minCoreVersion() {
        return "2.0.0";
    }

    /**
     * @return the *maximum* version of the jsMacros core that this extension is compatible with.
     * @since 1.9.0
     * @return
     */
    default String maxCoreVersion() {
        return "2.0.0";
    }

    void init(Core<?, ?> runner);

    default Map<String, String> getTranslations(String lang) {
        return getTranslationsInternal(this.getClass(), "assets/jsmacros/" + getExtensionName() + "/lang/" + lang + ".json");
    }

    static Map<String, String> getTranslationsInternal(Class<?> clazz, String fname) {
        JsonElement json;
        try (Reader reader = new InputStreamReader(clazz.getResourceAsStream("/" + fname))) {
            json = new JsonParser().parse(reader);
        } catch (Exception e) {
            return new HashMap<>();
        }

        if (json.isJsonObject()) {
            return json.getAsJsonObject().entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, v -> v.getValue().getAsString()));
        }
        return new HashMap<>();
    }

}
