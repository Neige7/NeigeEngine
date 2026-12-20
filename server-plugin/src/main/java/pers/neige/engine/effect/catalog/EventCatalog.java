package pers.neige.engine.effect.catalog;

import java.io.IOException;
import java.util.Set;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.effect.EffectManager;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.common.network.ClientEventCommand;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EventCatalog {
    private static final @NonNull Set<String> TYPES = Set.of("ready", "tick", "key-press",
        "key-release", "key-long", "key-short", "signal");
    private static final @NonNull Set<String> FIELDS = Set.of("enabled", "event", "source",
        "auto-subscribe", "delay-ticks", "throttle-ticks", "debounce-ticks", "actions", "unload-actions");

    public static boolean supports(@NonNull NbtCompound entries, @NonNull String id, @NonNull ClientLink link) {
        val entry = entries.getCompound(id);
        return entry != null && (!entry.contains("unload-actions") || link.supports(ClientCapabilities.EVENT_UNLOAD));
    }

    public static @NonNull NbtCompound forClient(@NonNull NbtCompound entries, @NonNull ClientLink link) {
        if (link.supports(ClientCapabilities.EVENT_UNLOAD)) return entries;
        val result = new NbtCompound();
        for (val id : entries.values().keySet()) {
            if (supports(entries, id, link)) result.putCompound(id, entries.getCompound(id));
        }
        return result;
    }

    public static @NonNull NbtCompound load(@NonNull ConfigurationSection entries) throws IOException {
        val result = new NbtCompound();
        for (val id : entries.getKeys(false)) {
            val node = entries.getConfigurationSection(id);
            val path = "events/ 中 " + id + " 的";
            if (node == null || !ClientEventCommand.validName(id)) throw new IOException(path + "标识或格式无效");
            if (node.contains("enabled") && !node.isBoolean("enabled")) throw new IOException(path + " enabled 应为布尔值");
            if (!node.getBoolean("enabled", true)) continue;
            if (result.values().size() >= 128) throw new IOException("events/ 最多启用 128 项监听");
            if (!FIELDS.containsAll(node.getKeys(false))) throw new IOException(path + "字段不受支持");
            val event = node.getString("event", "");
            if (!TYPES.contains(event)) throw new IOException(path + " event 不受支持");
            if (node.contains("source") && (!node.isString("source") || !ClientEventCommand.validName(node.getString("source", ""))
                || "tick".equals(event) || "ready".equals(event))) throw new IOException(path + " source 无效");
            if (node.contains("auto-subscribe") && !node.isBoolean("auto-subscribe")) {
                throw new IOException(path + " auto-subscribe 应为布尔值");
            }
            for (val key : java.util.List.of("delay-ticks", "throttle-ticks", "debounce-ticks")) {
                if (node.contains(key) && (!node.isInt(key) || node.getInt(key) < 0 || node.getInt(key) > 72000)) {
                    throw new IOException(path + " " + key + " 应为 0 至 72000 的整数");
                }
            }
            if (node.getInt("debounce-ticks") > 0 && (node.getInt("throttle-ticks") > 0 || "tick".equals(event))) {
                throw new IOException(path + "防抖不能与节流或每刻触发同时使用");
            }
            for (val field : java.util.List.of("actions", "unload-actions")) {
                if (field.equals("unload-actions") && !node.contains(field)) continue;
                if (!(node.isString(field) || node.isList(field) || node.isConfigurationSection(field))
                    || node.contains(field + ".server") || node.contains(field + ".client")) {
                    throw new IOException(path + " " + field + " 需要直接填写公开的客户端动作");
                }
            }
            result.putCompound(id, EffectManager.publicData(node));
        }
        return result;
    }
}
