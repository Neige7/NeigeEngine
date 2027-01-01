package pers.neige.engine.item;

import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.ItemNbtPath;
import pers.neige.engine.common.nbt.ItemNodeQuery;

/** One short-lived view per match. Read the original display strings without serializing the stack. */
public abstract class LegacyItemView<T> {
    private final @Nullable T root;
    private final @Nullable T display;
    private boolean readName, readPlain;
    private @Nullable String name, plainName;
    private @Nullable List<String> lore, plainLore;

    protected LegacyItemView(@Nullable T root) {
        this.root = root;
        display = root == null ? null : child(root, "display");
    }

    protected abstract @Nullable T child(@NonNull T tag, @NonNull String key);
    protected abstract @Nullable String literal(@NonNull T tag);
    protected abstract @NonNull String value(@NonNull T tag);

    public @Nullable String name(boolean plain) {
        if (display == null) return null;
        if (plain ? readPlain : readName) return plain ? plainName : name;
        val tag = child(display, "Name");
        val raw = tag == null ? null : literal(tag);
        val text = raw == null ? null : JsonItemText.render(raw, plain);
        if (plain) { readPlain = true; plainName = text; }
        else { readName = true; name = text; }
        return text;
    }

    public @NonNull List<String> lore(boolean plain) {
        if (display == null) return List.of();
        val cached = plain ? plainLore : lore;
        if (cached != null) return cached;
        val tag = child(display, "Lore");
        val lines = tag instanceof List<?> list ? readLines(list, plain) : List.<String>of();
        if (plain) plainLore = lines;
        else lore = lines;
        return lines;
    }

    @SuppressWarnings("unchecked")
    private @NonNull List<String> readLines(@NonNull List<?> list, boolean plain) {
        val lines = new ArrayList<String>(list.size());
        for (val line : list) {
            val raw = literal((T) line);
            val text = raw == null ? null : JsonItemText.render(raw, plain);
            if (text == null) return List.of();
            lines.add(text);
        }
        return lines;
    }

    public @Nullable String nbt(@NonNull String path) {
        val tag = descend(root, ItemNbtPath.keys(path), 0);
        return tag == null ? null : value(tag);
    }

    @SuppressWarnings("unchecked")
    public @Nullable String nodeValue(@NonNull ItemNodeQuery query) {
        val path = query.path();
        if (!query.listOperation()) return query.component() ? component(path) : nbt(path);
        val keys = query.component() ? componentKeys(path) : ItemNbtPath.keys(path);
        val tag = keys == null ? null : descend(root, keys, 0);
        return tag instanceof List<?> list ? query.format(list.size(), i -> value((T) list.get(i))) : null;
    }

    private @Nullable T descend(@Nullable T tag, @NonNull List<String> keys, int start) {
        for (int i = start; i < keys.size() && tag != null; i++) {
            val key = keys.get(i);
            if (key.isEmpty()) return null;
            if (tag instanceof List<?> list) {
                try {
                    int index = Integer.parseInt(key);
                    if (index < 0 || index >= list.size()) return null;
                    @SuppressWarnings("unchecked") T entry = (T) list.get(index);
                    tag = entry;
                } catch (NumberFormatException invalid) { return null; }
            } else tag = child(tag, key);
        }
        return tag;
    }

    // Intrinsic values are supplied lazily from the original stack, including untagged items.
    protected @Nullable String intrinsic(@NonNull String id) { return null; }

    private static @Nullable String property(@NonNull String path) {
        val id = path.startsWith("minecraft:") ? path.substring(10) : path;
        return switch (id) {
            case "max_stack_size", "max_damage", "rarity" -> id;
            default -> null;
        };
    }

    // Map only well-defined equivalents. An unknown component must not satisfy exists: false.
    private @Nullable List<String> componentKeys(@NonNull String path) {
        val keys = ItemNbtPath.keys(path);
        if (keys.contains("")) return null;
        val id = keys.remove(0);
        val type = id.startsWith("minecraft:") ? id.substring(10) : id;
        // DataFixers promote the single model index to the first element of floats.
        if (type.equals("custom_model_data") && keys.size() == 2 && "floats".equals(keys.get(0))
            && "0".equals(keys.get(1))) keys.clear();
        if (type.equals("potion_contents") && !keys.isEmpty()) {
            val name = switch (keys.get(0)) {
                case "potion" -> "Potion";
                case "custom_color" -> "CustomPotionColor";
                case "custom_effects" -> "CustomPotionEffects";
                default -> null;
            };
            if (name == null) return null;
            keys.set(0, name);
            return keys;
        }
        val prefix = switch (type) {
            case "custom_data" -> List.<String>of();
            case "custom_name" -> List.of("display", "Name");
            case "lore" -> List.of("display", "Lore");
            case "dyed_color" -> List.of("display", "color");
            case "map_color" -> List.of("display", "MapColor");
            case "map_id" -> List.of("map");
            case "map_decorations" -> List.of("Decorations");
            case "enchantments" -> List.of("Enchantments");
            case "stored_enchantments" -> List.of("StoredEnchantments");
            case "attribute_modifiers" -> List.of("AttributeModifiers");
            case "block_entity_data" -> List.of("BlockEntityTag");
            case "entity_data" -> List.of("EntityTag");
            case "block_state" -> List.of("BlockStateTag");
            case "bundle_contents" -> List.of("Items");
            case "charged_projectiles" -> List.of("ChargedProjectiles");
            case "damage" -> List.of("Damage");
            case "custom_model_data" -> List.of("CustomModelData");
            case "repair_cost" -> List.of("RepairCost");
            case "unbreakable" -> List.of("Unbreakable");
            default -> null;
        };
        if (prefix == null) return null;
        keys.addAll(0, prefix);
        return keys;
    }

    public @Nullable Boolean exists(@NonNull String path) {
        val id = property(path);
        if (id != null) return intrinsic(id) != null;
        val keys = componentKeys(path);
        return keys == null ? null : descend(root, keys, 0) != null;
    }

    public @Nullable String component(@NonNull String path) {
        val id = property(path);
        if (id != null) return intrinsic(id);
        val keys = componentKeys(path);
        val tag = keys == null ? null : descend(root, keys, 0);
        return tag == null ? null : value(tag);
    }
}
