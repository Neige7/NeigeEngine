package pers.neige.engine.client.effect;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.val;

/** Optional model-local inputs. Scripts execute in the same bounded interpreter as the keys. */
public final class ModelExpressions {
    private final @NonNull Map<String, Object> inputs = new HashMap<>();
    private final @NonNull List<Molang.Expression> initialize = new ArrayList<>(), pre = new ArrayList<>();

    public ModelExpressions(@NonNull JsonObject source, @NonNull Consumer<String> warning) {
        if (!source.has("neigeengine:molang")) return;
        if (!(source.get("neigeengine:molang") instanceof JsonObject section)) {
            warning.accept("neigeengine:molang");
            return;
        }
        for (val group : List.of("properties", "arrays", "initialize", "pre_animation")) {
            if (!section.has(group)) continue;
            try {
                val data = section.get(group);
                if (group.equals("initialize") || group.equals("pre_animation")) {
                    val lines = data.getAsJsonArray();
                    if (lines.size() > 32) throw new IllegalArgumentException();
                    for (int i = 0; i < lines.size(); i++) {
                        try {
                            val expression = Molang.compile(lines.get(i).getAsString());
                            (group.equals("initialize") ? initialize : pre).add(expression);
                        } catch (RuntimeException invalid) {
                            warning.accept("neigeengine:molang." + group + "[" + i + "]");
                        }
                    }
                    continue;
                }
                val table = data.getAsJsonObject();
                if (table.size() > 128) throw new IllegalArgumentException();
                val properties = new HashMap<String, Object>();
                for (val entry : table.entrySet()) {
                    val key = entry.getKey();
                    if (key.isBlank() || key.length() > 128) throw new IllegalArgumentException();
                    if (group.equals("properties")) properties.put(key, literal(entry.getValue()));
                    else {
                        val array = entry.getValue().getAsJsonArray();
                        if (array.size() > 128) throw new IllegalArgumentException();
                        val values = new ArrayList<Object>(array.size());
                        for (val item : array) values.add(literal(item));
                        inputs.put("array." + key.toLowerCase(Locale.ROOT), List.copyOf(values));
                    }
                }
                if (!properties.isEmpty()) inputs.put("q.property", Map.copyOf(properties));
            } catch (RuntimeException invalid) {
                warning.accept("neigeengine:molang." + group);
            }
        }
    }

    private static @NonNull Object literal(@NonNull JsonElement value) {
        val p = value.getAsJsonPrimitive();
        if (p.isNumber()) return AnimationClip.number(value);
        if (p.isBoolean()) return p.getAsBoolean();
        if (p.getAsString().length() > 256) throw new IllegalArgumentException();
        return p.getAsString();
    }

    public void bind(@NonNull Set<String> requested, @NonNull Map<String, Object> constants) {
        for (val script : initialize) requested.addAll(script.inputs());
        for (val script : pre) requested.addAll(script.inputs());
        constants.putAll(inputs);
    }

    public void apply(Molang.@NonNull Context context) {
        if (context.firstFrame()) for (val line : initialize) line.eval(context);
        for (val line : pre) line.eval(context);
    }
}
