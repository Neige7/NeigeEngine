package pers.neige.engine.effect.input;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;

/** Only public input metadata goes to the client. The server still owns the actions and guards. */
public final class KeyBindings {
    private static final @NonNull Pattern KEY = Pattern.compile(
        "key\\.(?:mouse\\.(?:left|right|middle|[4-8])|keyboard\\.(?:[a-z0-9]|f(?:[1-9]|1[0-9]|2[0-5])"
        + "|keypad\\.(?:[0-9]|add|decimal|enter|equal|multiply|divide|subtract)|(?:num|caps|scroll)\\.lock"
        + "|(?:left|right)(?:\\.(?:alt|control|shift|win|bracket))?|up|down|apostrophe|backslash|comma|equal"
        + "|grave\\.accent|minus|period|semicolon|slash|space|tab|enter|escape|backspace|delete|end|home|insert"
        + "|page\\.(?:down|up)|pause|menu|print\\.screen|world\\.[12]))");

    public static @NonNull Set<String> enabled(@NonNull ConfigurationSection bindings) {
        val ids = bindings.getKeys(false);
        ids.removeIf(id -> !bindings.getConfigurationSection(id).getBoolean("enabled", true));
        return ids;
    }

    public static @NonNull NbtCompound compile(@NonNull String id, @NonNull ConfigurationSection entry,
                                         @NonNull Map<String, String> codes) throws IOException {
        val prefix = "keys/ 中 " + id + " 的 ";
        val modifiers = KeyState.modifiers(strings(entry, "modifiers", prefix));
        val chord = strings(entry, "chord", prefix).stream().sorted().toList();
        val steps = strings(entry, "sequence", prefix);
        val key = entry.getString("key", "");
        val result = new NbtCompound().putString("display-name", entry.getString("display-name", id))
            .putString("category", entry.getString("category", "NeigeEngine"));
        if (entry.getBoolean("remappable", false)) result.putBoolean("remappable", true);
        if (modifiers != 0) result.putInt("modifiers", modifiers);
        if (entry.contains("sequence")) {
            if (entry.contains("key") || entry.contains("chord") || steps.size() < 2 || steps.size() > 16) {
                throw new IOException(prefix + "sequence 应为 2 到 16 项，不能与 key 或 chord 同时使用");
            }
            val window = entry.getInt("sequence-ticks", 12);
            if (entry.contains("sequence-ticks") && !entry.isInt("sequence-ticks") || window < 1 || window > 1200) {
                throw new IOException(prefix + "sequence-ticks 应为 1 到 1200 的整数");
            }
            result.put("sequence", steps).putInt("sequence-ticks", window);
        } else {
            if (!KEY.matcher(key).matches() || entry.contains("sequence-ticks")) {
                throw new IOException(prefix + "key 不正确或单键误填 sequence-ticks");
            }
            result.putString("key", key);
            if (entry.contains("chord")) {
                if (chord.isEmpty() || chord.size() > 8 || chord.contains(key) || new HashSet<>(chord).size() != chord.size()) {
                    throw new IOException(prefix + "chord 应为 1 到 8 个不同的前置键，不得包含主键");
                }
                result.put("chord", chord);
            }
        }
        val previous = codes.putIfAbsent(key + ":" + modifiers + ":" + chord + ":" + steps, id);
        if (previous != null) throw new IOException("keys/ 中 " + previous + " 和 " + id + " 的按键组合重复");
        return result;
    }

    private static @NonNull List<String> strings(@NonNull ConfigurationSection entry, @NonNull String field,
                                                 @NonNull String prefix) throws IOException {
        if (!entry.contains(field)) return List.of();
        val list = entry.getList(field);
        if (list == null || list.stream().anyMatch(value -> !(value instanceof String name)
            || !field.equals("modifiers") && !KEY.matcher(name).matches())) {
            throw new IOException(prefix + field + " 应为有效的按键列表");
        }
        return entry.getStringList(field);
    }

    public static boolean supported(@NonNull NbtCompound key, @NonNull ClientLink link) {
        return link.supports(ClientCapabilities.KEY_SEQUENCES)
            || !key.contains("chord") && !key.contains("sequence") && key.getString("key", "").startsWith("key.keyboard.");
    }

    public static @NonNull NbtCompound visible(@NonNull NbtCompound keys, @NonNull ClientLink link) {
        if (link.supports(ClientCapabilities.KEY_SEQUENCES)) return keys;
        val result = new NbtCompound();
        for (val id : keys.values().keySet()) {
            val key = keys.getCompound(id);
            if (supported(key, link)) result.putCompound(id, key);
        }
        return result;
    }
}
