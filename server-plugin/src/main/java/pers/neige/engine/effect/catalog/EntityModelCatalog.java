package pers.neige.engine.effect.catalog;

import java.io.IOException;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.manager.EntityConditionCatalog;

/** Automatic appearances expose only model IDs and predicates evaluated on the client. */
public record EntityModelCatalog(@NonNull NbtCompound rules, @NonNull NbtCompound conditions) {
    public static final @NonNull EntityModelCatalog EMPTY = new EntityModelCatalog(new NbtCompound(), new NbtCompound());
    private static final @NonNull Set<String> FIELDS = Set.of("enabled", "priority", "model", "entity-condition", "rule");
    private static final int REQUIRED = ClientCapabilities.ENTITY_MODELS_AUTO | ClientCapabilities.ENTITY_MODEL
        | ClientCapabilities.ENTITY_RULES | ClientCapabilities.ENTITY_PREDICATES;

    public static @NonNull EntityModelCatalog load(@NonNull ConfigurationSection entries, @NonNull EntityConditionCatalog entities,
                                            @NonNull NbtCompound presets) throws IOException {
        val rules = new NbtCompound();
        val conditions = new NbtCompound();
        for (val id : entries.getKeys(false)) {
            val section = entries.getConfigurationSection(id);
            val source = "entity-models/ 中 " + id;
            if (id.isBlank() || section == null || section.contains("enabled") && !section.isBoolean("enabled")) {
                throw new IOException(source + " 需要非空标识、配置节及布尔型 enabled");
            }
            if (!section.getBoolean("enabled", true)) continue;
            if (rules.values().size() >= 128) throw new IOException("entity-models/ 最多启用 128 条规则");
            if (!FIELDS.containsAll(section.getKeys(false))) throw new IOException(source + " 包含未知字段");
            val priority = section.getInt("priority", 0);
            if (section.contains("priority") && !section.isInt("priority") || priority < 0 || priority > 1024) {
                throw new IOException(source + " 的 priority 需要 0 到 1024 的整数");
            }
            val model = section.getString("model", "");
            val preset = presets.getCompound(model);
            if (!section.isString("model") || model.isBlank() || preset == null || !"model".equals(preset.getString("type", ""))) {
                throw new IOException(source + " 的 model 需要引用已有模型预设");
            }
            val rule = entities.rule(source, section);
            for (val name : rule.names()) {
                if (!conditions.contains(name)) conditions.putCompound(name, entities.named().get(name).toNbt());
            }
            rules.putCompound(id, rule.writeTo(new NbtCompound().putString("model", model).putInt("priority", priority)));
        }
        if (rules.values().isEmpty()) return EMPTY;
        if (NbtCodec.encode(rules).length + NbtCodec.encode(conditions).length > 128 * 1024) {
            throw new IOException("entity-models/ 规则与引用的实体条件合计超过 128 KiB");
        }
        return new EntityModelCatalog(rules, conditions);
    }

    public void writeTo(@NonNull NbtCompound reply, @NonNull ClientLink link) {
        if (!link.ready() || !link.supports(REQUIRED) || rules.values().isEmpty()) return;
        reply.putCompound("entity-models", rules).putCompound("model-entity-conditions", conditions);
    }
}
