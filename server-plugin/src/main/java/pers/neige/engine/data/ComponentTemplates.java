package pers.neige.engine.data;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.jetbrains.annotations.Nullable;

/** Expand local and shared templates once, before compiling either action layer. */
@RequiredArgsConstructor
final class ComponentTemplates {
    private final @Nullable ConfigurationSection library;
    private final @Nullable ConfigurationSection shared;
    private final @NonNull Set<String> active = new HashSet<>();
    private int expanded;

    ComponentTemplates(@Nullable ConfigurationSection library) {
        this(library, null);
    }

    @NonNull ConfigurationSection enter(@NonNull ConfigurationSection instance) {
        val name = instance.getString("template");
        if (name == null) return instance;
        val sourceLibrary = library != null && library.contains(name) ? library : shared;
        val definition = sourceLibrary == null || name.isBlank() ? null : sourceLibrary.getConfigurationSection(name);
        val root = definition == null ? null : definition.getConfigurationSection("root");
        if (root == null || root.contains("template")) throw new IllegalArgumentException("Invalid component template " + name);
        if (!active.add(name)) throw new IllegalArgumentException("Recursive component template " + name);
        if (++expanded > 4096 || active.size() > 64) throw new IllegalArgumentException("Too many component templates");
        val props = new LinkedHashMap<String, Object>();
        for (val source : List.of(definition, instance)) {
            val values = source.getConfigurationSection("props");
            if (values != null) props.putAll(values.getValues(false));
        }
        val result = new MemoryConfiguration();
        for (val key : root.getKeys(false)) {
            if (!instance.contains(key)) set(result, key, resolve(root.get(key), props));
        }
        for (val key : instance.getKeys(false)) {
            if (!key.equals("template") && !key.equals("props")) result.set(key, instance.get(key));
        }
        return result;
    }

    void leave(@NonNull ConfigurationSection instance) {
        active.remove(instance.getString("template"));
    }

    private static void set(@NonNull ConfigurationSection section, @NonNull String key, @Nullable Object value) {
        if (value instanceof Map<?, ?> map) section.createSection(key, map);
        else section.set(key, value);
    }

    private static @Nullable Object resolve(@Nullable Object value, @NonNull Map<String, Object> props) {
        if (value instanceof String text && text.startsWith("<prop::") && text.endsWith(">")) {
            val key = text.substring(7, text.length() - 1);
            if (!props.containsKey(key)) throw new IllegalArgumentException("Missing component property " + key);
            return props.get(key);
        }
        if (value instanceof ConfigurationSection section) return resolve(section.getValues(false), props);
        if (value instanceof Map<?, ?> map) {
            val result = new LinkedHashMap<String, Object>();
            map.forEach((key, item) -> result.put(String.valueOf(key), resolve(item, props)));
            return result;
        }
        if (value instanceof List<?> list) {
            val result = new ArrayList<Object>(list.size());
            for (val item : list) result.add(resolve(item, props));
            return result;
        }
        return value;
    }
}
