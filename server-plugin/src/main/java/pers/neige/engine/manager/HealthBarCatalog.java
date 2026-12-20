package pers.neige.engine.manager;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.effect.ClientLink;

/** Only public GUI data and selection settings are shared with compatible clients. */
record HealthBarCatalog(@NonNull NbtCompound all, @NonNull NbtCompound conditions,
                        @NonNull NbtCompound basicRules, @NonNull NbtCompound basicConditions, @NonNull NbtCompound legacy,
                        @NonNull EntityConditionCatalog entities) {
    static final @NonNull HealthBarCatalog EMPTY = new HealthBarCatalog(new NbtCompound(), new NbtCompound(),
        new NbtCompound(), new NbtCompound(), new NbtCompound(), EntityConditionCatalog.EMPTY);
    private static final @NonNull Set<String> FIELDS = Set.of("enabled", "gui", "type", "names", "entity-types",
        "entity-condition", "rule", "colors", "range", "bars", "health-per-bar", "animation-ticks", "bar-width", "priority", "hud-y");

    void writeTo(@NonNull NbtCompound reply, @NonNull ClientLink link) {
        if (!link.supports(ClientCapabilities.HEALTH_GUI)) return;
        if (link.supports(ClientCapabilities.ENTITY_RULES | ClientCapabilities.ENTITY_PREDICATES)) {
            reply.putCompound("health-bars", all).putCompound("entity-conditions", conditions);
        } else if (link.supports(ClientCapabilities.ENTITY_RULES)) {
            reply.putCompound("health-bars", basicRules).putCompound("entity-conditions", basicConditions);
        } else {
            reply.putCompound("health-bars", legacy);
        }
    }

    static @NonNull HealthBarCatalog load(@NonNull ConfigurationSection source, @NonNull ConfigurationSection definitions,
        @NonNull BiFunction<String, ConfigurationSection, @Nullable NbtCompound> resolveGui) throws IOException {
        val entities = EntityConditionCatalog.load(definitions);
        val all = new NbtCompound();
        val conditions = new NbtCompound();
        val basicRules = new NbtCompound();
        val basicConditions = new NbtCompound();
        val legacy = new NbtCompound();
        for (val id : source.getKeys(false)) {
            val section = source.getConfigurationSection(id);
            if (section == null || !id.matches("[a-zA-Z0-9_-]{1,64}")
                || section.contains("enabled") && !section.isBoolean("enabled")) throw invalid(id);
            if (!section.getBoolean("enabled", true)) continue;
            if (!FIELDS.containsAll(section.getKeys(false)) || all.values().size() >= 32) throw invalid(id);
            val gui = resolveGui.apply(id, section);
            if (gui == null) throw invalid(id);
            val data = settings(id, section).putCompound("gui", gui);
            boolean advanced = false;
            if (section.contains("entity-condition") || section.contains("rule")) {
                if (section.contains("names") || section.contains("entity-types")) {
                    throw new IOException("health-bars/ 中 " + id + " 不能混用旧版名称、类型与新版实体规则");
                }
                val rule = entities.rule("health-bars/ 中 " + id, section);
                advanced = rule.requiresAdvanced();
                for (val name : rule.names()) {
                    if (!conditions.contains(name)) conditions.putCompound(name, entities.named().get(name).toNbt());
                    if (!advanced) basicConditions.putCompound(name, conditions.getCompound(name));
                }
                val flat = rule.legacy();
                if (flat != null) {
                    data.values().forEach(flat::putTag);
                    legacy.putCompound(id, flat);
                }
                rule.writeTo(data);
            } else {
                val names = values(id, section, "names");
                val types = values(id, section, "entity-types");
                if (names.values().isEmpty() && types.values().isEmpty()) throw invalid(id);
                data.putCompound("names", names).putCompound("entity-types", types);
                legacy.putCompound(id, data);
            }
            all.putCompound(id, data);
            if (!advanced) basicRules.putCompound(id, data);
        }
        if (NbtCodec.encode(all).length + NbtCodec.encode(conditions).length > 128 * 1024
            || NbtCodec.encode(legacy).length > 128 * 1024) throw new IOException("health-bars/ 模板与实体条件合计超过 128 KiB");
        return new HealthBarCatalog(all, conditions, basicRules, basicConditions, legacy, entities);
    }

    private static @NonNull NbtCompound settings(@NonNull String id, @NonNull ConfigurationSection section) throws IOException {
        val type = section.getString("type", "");
        if (!List.of("hud", "world").contains(type) || section.contains("bars") && section.contains("health-per-bar")) throw invalid(id);
        val colors = new NbtCompound();
        val palette = section.contains("colors") ? section.getStringList("colors") : List.of("EA535B", "42B8D1");
        if (palette.isEmpty() || palette.size() > 16) throw invalid(id);
        for (val color : palette) {
            if (!color.matches("[0-9A-Fa-f]{6}")) throw invalid(id);
            colors.putInt(Integer.toString(colors.values().size()), 0xff000000 | Integer.parseInt(color, 16));
        }
        val settings = new NbtCompound().putString("type", type).putCompound("colors", colors);
        for (val field : List.of("range", "bars", "health-per-bar", "animation-ticks", "bar-width", "priority", "hud-y")) {
            if (!section.contains(field)) continue;
            int value = section.getInt(field);
            int maximum = switch (field) {
                case "range" -> 64;
                case "bars" -> 100;
                case "health-per-bar" -> 1000000;
                case "animation-ticks" -> 60;
                default -> 1024;
            };
            int minimum = List.of("priority", "animation-ticks", "hud-y").contains(field) ? 0 : 1;
            if (!section.isInt(field) || value < minimum || value > maximum) throw invalid(id);
            settings.putInt(field, value);
        }
        return settings;
    }

    private static @NonNull NbtCompound values(@NonNull String id, @NonNull ConfigurationSection section,
                                               @NonNull String key) throws IOException {
        val result = new NbtCompound();
        if (!section.contains(key)) return result;
        if (!section.isList(key)) throw invalid(id);
        for (val entry : section.getStringList(key)) {
            if (entry.isBlank() || entry.length() > 128 || result.values().size() >= 128
                || "entity-types".equals(key) && !"hostile".equals(entry) && !entry.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw invalid(id);
            }
            result.putBoolean(entry, true);
        }
        return result;
    }

    private static @NonNull IOException invalid(@NonNull String id) {
        return new IOException("health-bars/ 中 " + id + " 的界面、匹配规则、配色或数值范围不正确");
    }
}
