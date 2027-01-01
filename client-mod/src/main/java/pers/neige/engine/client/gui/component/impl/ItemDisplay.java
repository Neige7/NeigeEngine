package pers.neige.engine.client.gui.component.impl;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Literal display bindings. In particular, a replacement is never a second evaluator or node. */
final class ItemDisplay {
    private static final Pattern VARIABLE = Pattern.compile("<([^<>:]+)>");
    private final JsonObject fields;

    ItemDisplay(JsonObject fields) {
        this.fields = fields;
    }

    static boolean enabled(JsonObject fields) {
        if (fields.has("item") && fields.get("item").isJsonPrimitive()
            && "<tooltip-item>".equals(fields.get("item").getAsString())) return false;
        return fields.has("item-stack") || fields.has("inventory-slot") || fields.has("show-tooltip")
            || fields.has("badge") || fields.has("lines") || fields.has("decorations") || fields.has("draw")
            || fields.has("when") || fields.has("inset") || fields.has("required") || fields.has("mark");
    }

    static String variable(JsonElement field) {
        if (field == null || !field.isJsonPrimitive()) return null;
        var match = VARIABLE.matcher(field.getAsString());
        return match.matches() ? match.group(1) : null;
    }

    static String expand(String template, Function<String, String> read) {
        if (template.indexOf('<') < 0) return template;
        return VARIABLE.matcher(template).replaceAll(match -> {
            String value = read.apply(match.group(1));
            return value == null ? "" : java.util.regex.Matcher.quoteReplacement(value);
        });
    }

    private String text(String name, String fallback, Function<String, String> read) {
        var value = fields.get(name);
        if (value == null) return fallback;
        if (!value.isJsonPrimitive()) return "";
        return expand(value.getAsString(), read);
    }

    private boolean flag(String name, boolean fallback, Function<String, String> read) {
        String value = text(name, Boolean.toString(fallback), read);
        return "true".equalsIgnoreCase(value) || "1".equals(value);
    }

    private int number(String name, int fallback, Function<String, String> read) {
        String value = text(name, Integer.toString(fallback), read);
        if (value.isEmpty() || value.length() > 9) return -1;
        int result = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') return -1;
            result = result * 10 + (c - '0');
        }
        return result;
    }

    boolean shown(Function<String, String> read) {
        return flag("when", true, read);
    }

    private List<String> lines(Function<String, String> read) {
        var raw = fields.get("lines");
        if (raw == null) return List.of();
        Iterable<JsonElement> values = raw.isJsonArray() ? raw.getAsJsonArray() : List.of(raw);
        var lines = new ArrayList<String>();
        for (var line : values) {
            if (line.isJsonPrimitive()) expand(line.getAsString(), read).lines().filter(s -> !s.isBlank()).forEach(lines::add);
        }
        return List.copyOf(lines);
    }

    record Icon(float x, float y, float scale, String countLabel) {}

    record Value(String encoded, int slot, String material, int count, int size, int inset, String badge,
                 boolean draw, boolean decorations, boolean tooltip, boolean required, boolean mark,
                 List<String> lines, Map<String, String> inputs) {
        // Compare the raw inputs used for this paint. Never expand tooltip text during a tooltip event.
        boolean current(Function<String, String> read) {
            for (var input : inputs.entrySet()) {
                if (!input.getValue().equals(java.util.Objects.toString(read.apply(input.getKey()), ""))) return false;
            }
            return true;
        }

        List<String> tooltipLines(Object painted, Object requested, boolean hovered, boolean carried,
                                  boolean hidden, BooleanSupplier current) {
            if (!hovered || !tooltip || requested == null || requested != painted || carried || hidden) return null;
            return current.getAsBoolean() ? lines : null;
        }

        Icon icon(int width, int height) {
            int edge = Math.min(size, Math.min(width, height) - inset * 2);
            if (!draw || edge <= 0) return null;
            return new Icon((width - edge) * .5f, (height - edge) * .5f, edge / 16f, badge == null ? null : "");
        }

        boolean acceptsEmpty() {
            return !required && (encoded != null ? encoded.isEmpty() : slot >= 0 || "minecraft:air".equals(material));
        }
    }

    String material(Function<String, String> read) {
        return fields.has("item-stack") || fields.has("inventory-slot") ? "minecraft:air" : text("item", "minecraft:air", read);
    }

    int count(Function<String, String> read) {
        return fields.has("item-stack") || fields.has("inventory-slot") ? 1 : Math.max(1, number("count", 1, read));
    }

    Value resolve(Function<String, String> source) {
        var inputs = new HashMap<String, String>();
        Function<String, String> read = key -> inputs.computeIfAbsent(key,
            name -> java.util.Objects.toString(source.apply(name), ""));
        boolean inventory = fields.has("inventory-slot");
        boolean stack = fields.has("item-stack");
        if (!shown(read) || (inventory && stack)) return null;
        int slot = inventory ? number("inventory-slot", -1, read) : -1;
        int size = number("item-size", 16, read);
        int inset = number("inset", 0, read);
        if ((inventory && slot < 0) || size <= 0 || size > Short.MAX_VALUE || inset < 0 || inset > Short.MAX_VALUE) return null;
        String encoded = stack ? text("item-stack", "", read) : null;
        if (stack && !fields.get("item-stack").isJsonPrimitive()) return null;
        String badge = text("badge", null, read);
        if ((inventory || stack) && badge == null) badge = text("count", null, read);
        return new Value(encoded, slot, material(read), count(read),
            size, inset, badge, flag("draw", true, read), flag("decorations", true, read),
            flag("show-tooltip", false, read), flag("required", false, read), flag("mark", false, read), lines(read), Map.copyOf(inputs));
    }
}
