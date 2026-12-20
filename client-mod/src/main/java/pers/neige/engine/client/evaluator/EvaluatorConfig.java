package pers.neige.engine.client.evaluator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Small YAML/JSON-neutral helpers used by the portable client compiler. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EvaluatorConfig {

    @Nullable
    public static Map<String, Object> map(@Nullable Object value) {
        if (!(value instanceof Map<?, ?> raw)) return null;
        val result = new LinkedHashMap<String, Object>();
        for (Map.Entry<?, ?> entry : raw.entrySet()) result.put(String.valueOf(entry.getKey()), entry.getValue());
        return result;
    }

    @NonNull
    public static List<?> list(@Nullable Object value) {
        if (!(value instanceof Iterable<?> iterable)) return List.of();
        val result = new ArrayList<Object>();
        for (Object entry : iterable) result.add(entry);
        return result;
    }

    @Nullable
    public static String string(@NonNull Map<String, Object> config, @NonNull String key,
                                @Nullable String fallback) {
        val value = config.get(key);
        return value == null ? fallback : String.valueOf(value);
    }

    public static double decimal(@Nullable Object value, double fallback) {
        Double result = decimal(value);
        return result == null ? fallback : result;
    }

    @Nullable
    public static Double decimal(@Nullable Object value) {
        if (value instanceof Number number) return number.doubleValue();
        if (value == null) return null;
        try { return Double.parseDouble(String.valueOf(value)); }
        catch (NumberFormatException ignored) { return null; }
    }

    public static int integer(@Nullable Object value, int fallback) {
        if (value instanceof Number number) return number.intValue();
        if (value == null) return fallback;
        try { return Integer.parseInt(String.valueOf(value)); }
        catch (NumberFormatException ignored) {
            try { return (int) Double.parseDouble(String.valueOf(value)); }
            catch (NumberFormatException ignoredAgain) { return fallback; }
        }
    }
}
