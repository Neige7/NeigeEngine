package pers.neige.engine.effect.catalog;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import pers.neige.engine.common.item.CostumeCommand;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.effect.EffectManager;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.data.ItemCondition;
import pers.neige.engine.data.ItemMatcher;
import pers.neige.engine.manager.ItemConditionManager;

/** Keep the advertised definitions and costume command checks on the same reload snapshot. */
public record ItemModelCatalog(@NonNull NbtCompound all, @NonNull NbtCompound legacy, @NonNull NbtCompound basic) {
    public static final @NonNull Set<String> SLOTS = Set.of("head", "chest", "legs", "feet");

    public static @NonNull ItemModelCatalog load(@NonNull ConfigurationSection models,
                                           @NonNull Map<String, ItemCondition> named) throws IOException {
        val all = new NbtCompound();
        val legacy = new NbtCompound();
        for (val id : models.getKeys(false)) {
            val node = models.getConfigurationSection(id);
            val source = "item-models/ 中 " + id;
            if (node == null) throw new IOException(source + " 需要配置节");
            if (!node.getBoolean("enabled", true)) continue;
            val views = node.getConfigurationSection("views");
            if (id.isBlank() || id.contains(" ") || id.contains("/") || id.equals("restore")
                || views == null || views.getKeys(false).isEmpty()) throw new IOException(source + " 的标识或 views 不正确");
            for (val name : views.getKeys(false)) {
                val view = views.getConfigurationSection(name);
                if (view == null) continue;
                if (view.contains("dye-texture") && (!view.isInt("dye-texture") || view.getInt("dye-texture") < 0))
                    throw new IOException(source + " 的 views." + name + ".dye-texture 必须为从 0 开始的整数索引");
                if (view.contains("dye-mask") && !view.isString("dye-mask"))
                    throw new IOException(source + " 的 views." + name + ".dye-mask 必须为贴图路径");
            }
            val data = new NbtCompound().putCompound("views", EffectManager.publicData(views));
            if (node.contains("material")) {
                if (!node.isString("material") || !node.getString("material", "").matches("(?i)([a-z0-9_.-]+:)?[a-z0-9_./-]+")) {
                    throw new IOException(source + " 的旧版 material 无效");
                }
                val inline = ItemMatcher.legacyInline(node, source, named);
                for (val field : Set.of("material", "item-condition", "rule")) {
                    if (node.isConfigurationSection(field)) data.put(field, inline);
                    else if (node.contains(field)) {
                        if (node.getString(field, "").isBlank()) throw new IOException(source + " 的旧版 " + field + " 不能为空");
                        data.putString(field, node.getString(field));
                    }
                }
                legacy.putCompound(id, data);
            } else if (!node.contains("item-condition") && !node.contains("rule") && SLOTS.containsAll(views.getKeys(false))) {
                // An explicit costume has no automatic selector on either protocol.
                legacy.putCompound(id, data);
            } else {
                val matcher = ItemMatcher.load(node, source, named);
                if (!matcher.inline().isEmpty()) data.put("item-condition", matcher.inline());
                if (!matcher.expression().isEmpty()) data.putString("rule", matcher.expression());
            }
            all.putCompound(id, data);
        }
        return new ItemModelCatalog(all, ItemConditionManager.legacyModels(legacy, named, true),
            ItemConditionManager.legacyModels(legacy, named, false));
    }

    public static boolean modern(@NonNull ClientLink link) {
        return link.supports(ClientCapabilities.ITEM_RULES | ClientCapabilities.ITEM_COMPONENTS);
    }

    public boolean acceptsCostume(@NonNull ClientLink link, int extra, @NonNull String command) {
        if (!link.ready() || !link.supports(ClientCapabilities.ITEM_MODELS)) return false;
        val layer = CostumeCommand.parse(command);
        if (layer == null || layer.extended() && !ClientCapabilities.supportsExtra(extra, ClientCapabilities.COSTUME_LAYERS))
            return false;
        if (layer.model().equals("restore")) return true;
        val model = forClient(link).getCompound(layer.model());
        val views = model == null ? null : model.getCompound("views");
        return views != null && views.getCompound(layer.anchor()) != null;
    }

    public @NonNull NbtCompound forClient(@NonNull ClientLink link) {
        return modern(link) ? all : link.supports(ClientCapabilities.ITEM_COMPONENTS) ? legacy : basic;
    }
}
