package pers.neige.engine.client.evaluator;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.impl.ConditionEvaluator;
import pers.neige.engine.client.evaluator.impl.ConditionWeightEvaluator;
import pers.neige.engine.client.evaluator.impl.ContainsEvaluator;
import pers.neige.engine.client.evaluator.impl.JsEvaluator;
import pers.neige.engine.client.evaluator.impl.KeyEvaluator;
import pers.neige.engine.client.evaluator.impl.ParseEvaluator;
import pers.neige.engine.client.evaluator.impl.RawEvaluator;
import pers.neige.engine.client.evaluator.impl.TreeEvaluator;
import pers.neige.engine.client.evaluator.impl.TypeSafeEvaluator;
import pers.neige.engine.client.evaluator.impl.WeightEvaluator;
import pers.neige.engine.client.evaluator.impl.list.ListValueEvaluator;
import pers.neige.engine.client.evaluator.impl.list.ListWrappedEvaluator;
import pers.neige.engine.client.evaluator.impl.list.NullListElementEvaluator;
import pers.neige.engine.client.evaluator.impl.list.ScalarListEvaluator;
import org.jetbrains.annotations.Nullable;

/** Builds the complete portable Evaluator family from JSON/YAML-shaped values. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EvaluatorFactory {

    @NonNull
    public static <T> Evaluator<T> create(@NonNull ScriptRuntime runtime, @NonNull Class<T> type,
                                          @Nullable Object input) {
        return new TypeSafeEvaluator<>(runtime, type, createRaw(runtime, type, input));
    }

    @NonNull
    private static <T> Evaluator<T> createRaw(@NonNull ScriptRuntime runtime, @NonNull Class<T> type,
                                             @Nullable Object input) {
        if (input instanceof Evaluator<?>) {
            @SuppressWarnings("unchecked")
            Evaluator<T> evaluator = (Evaluator<T>) input;
            return evaluator;
        }
        val value = javaValue(input);
        if (value == null) return new Evaluator<>(runtime, type);
        ValueConverter<T> converter = converter(type);
        if (value instanceof String string) {
            val info = string.split(": ", 2);
            val key = info[0].toLowerCase(Locale.ROOT);
            val content = info.length > 1 ? info[1] : null;
            if ("js".equals(key)) return new JsEvaluator<>(runtime, type, content, converter);
            if ("raw".equals(key)) return new RawEvaluator<>(runtime, type, converter.convert(content));
            val staticValue = converter.parseStaticValue(string);
            return staticValue == null ? new ParseEvaluator<>(runtime, type, string, converter)
                : new RawEvaluator<>(runtime, type, staticValue);
        }
        if (value instanceof List<?> list) return new ScalarListEvaluator<>(runtime, type, list);
        val config = EvaluatorConfig.map(value);
        if (config == null) {
            T converted = converter.convert(value);
            return converted == null ? new Evaluator<>(runtime, type)
                : new RawEvaluator<>(runtime, type, converted);
        }
        val evaluatorType = EvaluatorConfig.string(config, "type", "").toLowerCase(Locale.ROOT);
        switch (evaluatorType) {
            case "condition" -> { return new ConditionEvaluator<>(runtime, type, config); }
            case "condition-weight", "condition_weight" -> {
                return new ConditionWeightEvaluator<>(runtime, type, config);
            }
            case "contains" -> { return new ContainsEvaluator<>(runtime, type, config); }
            case "double-tree", "double_tree" -> {
                return new TreeEvaluator<>(runtime, type, config, false);
            }
            case "int-tree", "int_tree", "integer-tree", "integer_tree" -> {
                return new TreeEvaluator<>(runtime, type, config, true);
            }
            case "key" -> { return new KeyEvaluator<>(runtime, type, config); }
            case "weight" -> { return new WeightEvaluator<>(runtime, type, config); }
            default -> { }
        }
        if (config.containsKey("condition")) return new ConditionEvaluator<>(runtime, type, config);
        if (config.size() == 1) {
            val entry = config.entrySet().iterator().next();
            if ("js".equalsIgnoreCase(entry.getKey())) {
                return new JsEvaluator<>(runtime, type, String.valueOf(entry.getValue()), converter);
            }
            if ("raw".equalsIgnoreCase(entry.getKey())) {
                return new RawEvaluator<>(runtime, type, converter.convert(entry.getValue()));
            }
        }
        T converted = converter.convert(value);
        return converted == null ? new Evaluator<>(runtime, type)
            : new RawEvaluator<>(runtime, type, converted);
    }

    @NonNull
    public static <T> Evaluator<List<T>> list(@NonNull ScriptRuntime runtime, @NonNull Class<T> elementType,
                                              @Nullable Object input) {
        if (input instanceof Evaluator<?>) {
            @SuppressWarnings("unchecked")
            Evaluator<List<T>> evaluator = (Evaluator<List<T>>) input;
            return evaluator;
        }
        val value = javaValue(input);
        if (value instanceof List<?> list) return new ListValueEvaluator<>(runtime, elementType, list);
        if (value == null) return new Evaluator<>(runtime, listType());
        if (value instanceof Map<?, ?> map && map.containsKey("type")
            && (map.get("type") == null || "null".equalsIgnoreCase(String.valueOf(map.get("type"))))) {
            return new NullListElementEvaluator<>(runtime);
        }
        return new ListWrappedEvaluator<>(runtime, create(runtime, elementType, value));
    }

    @Nullable
    public static Object javaValue(@Nullable JsonElement element) {
        if (element == null || element.isJsonNull()) return null;
        if (element.isJsonObject()) return javaValue(element.getAsJsonObject());
        if (element.isJsonArray()) return javaValue(element.getAsJsonArray());
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isBoolean()) return primitive.getAsBoolean();
        if (primitive.isNumber()) return primitive.getAsBigDecimal();
        return primitive.getAsString();
    }

    @Nullable
    public static Object javaValue(@Nullable Object value) {
        if (value instanceof JsonElement element) return javaValue(element);
        if (value instanceof Map<?, ?> map) {
            val result = new LinkedHashMap<String, Object>();
            for (Map.Entry<?, ?> entry : map.entrySet()) result.put(String.valueOf(entry.getKey()), javaValue(entry.getValue()));
            return result;
        }
        if (value instanceof Iterable<?> iterable) {
            val result = new ArrayList<Object>();
            for (Object entry : iterable) result.add(javaValue(entry));
            return result;
        }
        return value;
    }

    @NonNull
    private static Map<String, Object> javaValue(@NonNull JsonObject object) {
        val result = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) result.put(entry.getKey(), javaValue(entry.getValue()));
        return result;
    }

    @NonNull
    private static List<Object> javaValue(@NonNull JsonArray array) {
        val result = new ArrayList<Object>();
        for (JsonElement element : array) result.add(javaValue(element));
        return result;
    }

    @SuppressWarnings("unchecked")
    @NonNull
    private static <T> ValueConverter<T> converter(@NonNull Class<T> type) {
        if (type == String.class) return (ValueConverter<T>) new ValueConverter<String>() {
            @Override public @Nullable String convert(@Nullable Object value) {
                return value == null ? null : String.valueOf(value);
            }
            @Override public @Nullable String parseStaticValue(@NonNull String value) {
                return value.contains("<") && value.contains(">")
                    ? null : value;
            }
        };
        if (type == Integer.class) return (ValueConverter<T>) numeric(Integer.class);
        if (type == Long.class) return (ValueConverter<T>) numeric(Long.class);
        if (type == Double.class) return (ValueConverter<T>) numeric(Double.class);
        if (type == Boolean.class) return (ValueConverter<T>) new ValueConverter<Boolean>() {
            @Override public @Nullable Boolean convert(@Nullable Object value) {
                if (value instanceof Boolean booleanValue) return booleanValue;
                if (value == null) return null;
                if ("true".equalsIgnoreCase(String.valueOf(value))) return true;
                if ("false".equalsIgnoreCase(String.valueOf(value))) return false;
                return null;
            }
            @Override public @Nullable Boolean parseStaticValue(@NonNull String value) { return convert(value); }
        };
        return new ValueConverter<>() {
            @Override public @Nullable T convert(@Nullable Object value) {
                return type.isInstance(value) ? type.cast(value) : null;
            }
            @Override public @Nullable T parseStaticValue(@NonNull String value) { return convert(value); }
        };
    }

    @NonNull
    private static <T> ValueConverter<T> numeric(@NonNull Class<T> type) {
        return new ValueConverter<>() {
            @Override public @Nullable T convert(@Nullable Object value) {
                if (value == null) return null;
                Number number;
                if (value instanceof Number current) number = current;
                else {
                    try { number = Double.valueOf(String.valueOf(value)); }
                    catch (NumberFormatException ignored) { return null; }
                }
                Object result = type == Integer.class ? number.intValue()
                    : type == Long.class ? number.longValue() : number.doubleValue();
                @SuppressWarnings("unchecked") T converted = (T) result;
                return converted;
            }
            @Override public @Nullable T parseStaticValue(@NonNull String value) { return convert(value); }
        };
    }

    @SuppressWarnings("unchecked")
    @NonNull
    private static <T> Class<List<T>> listType() { return (Class<List<T>>) (Class<?>) List.class; }

    public interface ValueConverter<T> {
        @Nullable T convert(@Nullable Object value);
        @Nullable T parseStaticValue(@NonNull String value);
    }
}
