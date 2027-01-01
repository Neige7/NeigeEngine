package pers.neige.engine.item;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.ItemNbtPath;
import pers.neige.engine.common.nbt.ItemNodeQuery;

/** A short-lived view. Never retain across inventory updates, reloads or registry changes. */
@RequiredArgsConstructor
public final class ItemComponentView {
    @Getter private final @NonNull ItemStack stack;
    private final @NonNull Supplier<RegistryAccess> registries;
    private boolean nameRead, loreRead;
    private @Nullable Component customName;
    private @Nullable ItemLore description;
    private @Nullable String name;
    private @Nullable String plainName;
    private @Nullable List<String> lore;
    private @Nullable List<String> plainLore;
    // Most lookups touch one component and one path. Only index additional entries.
    private @Nullable Source<?> firstSource;
    private @Nullable Field firstField;
    private @Nullable Map<DataComponentType<?>, Source<?>> sources;
    private @Nullable Map<String, String> nbtValues;
    private @Nullable Map<String, Field> fields;

    private @Nullable Component readName() {
        if (!nameRead) {
            customName = stack.get(DataComponents.CUSTOM_NAME);
            nameRead = true;
        }
        return customName;
    }

    private @Nullable ItemLore readLore() {
        if (!loreRead) {
            description = stack.get(DataComponents.LORE);
            loreRead = true;
        }
        return description;
    }

    public @Nullable String name(boolean ignoreColor) {
        val cached = ignoreColor ? plainName : name;
        if (cached != null) return cached;
        val component = readName();
        if (component == null) return null;
        val result = ComponentText.render(component, ignoreColor);
        if (ignoreColor) plainName = result;
        else name = result;
        return result;
    }

    public @NonNull List<String> lore(boolean ignoreColor) {
        val cached = ignoreColor ? plainLore : lore;
        if (cached != null) return cached;
        val component = readLore();
        if (component == null) return List.of();
        val result = new ArrayList<String>(component.lines().size());
        for (val line : component.lines()) result.add(ComponentText.render(line, ignoreColor));
        if (ignoreColor) plainLore = result;
        else lore = result;
        return result;
    }

    public @Nullable String nbt(@NonNull String path) {
        val root = source(DataComponents.CUSTOM_DATA).encoded();
        if (root == null) return null;
        if (nbtValues == null) nbtValues = new HashMap<>(4);
        if (!nbtValues.containsKey(path)) {
            nbtValues.put(path, string(descend(root, ItemNbtPath.keys(path), 0)));
        }
        return nbtValues.get(path);
    }

    /** Unknown IDs or unencodable components must not satisfy a negative existence test. */
    public @Nullable Boolean exists(@NonNull String path) {
        return field(path).present;
    }

    public @Nullable String component(@NonNull String path) {
        return field(path).text();
    }

    public @Nullable String nodeValue(@NonNull ItemNodeQuery query) {
        val path = query.path();
        if (!query.listOperation()) return query.component() ? component(path) : nbt(path);
        val value = query.component() ? field(path).tag()
            : descend(source(DataComponents.CUSTOM_DATA).encoded(), ItemNbtPath.keys(path), 0);
        return value instanceof CollectionTag list ? query.format(list.size(), i -> string(list.get(i))) : null;
    }

    private @NonNull Field field(@NonNull String path) {
        if (firstField == null) firstField = new Field(path);
        if (firstField.path.equals(path)) return firstField;
        if (fields == null) fields = new HashMap<>(4);
        return fields.computeIfAbsent(path, Field::new);
    }

    /** Resolve a nested path once, but never encode a root just to test its presence. */
    private final class Field {
        private final @NonNull String path;
        private @Nullable Boolean present;
        private @Nullable Source<?> root;
        private @Nullable Tag nested;
        private @Nullable String text;

        Field(@NonNull String path) {
            this.path = path;
            // Dots and slashes are valid in registry IDs, unlike the legacy NBT shorthand.
            val keys = path.indexOf('`') < 0 ? null : ItemNbtPath.keys(path);
            val type = type(keys == null ? path : keys.getFirst());
            if (type == null || keys != null && keys.contains("")) return;
            val source = source(type);
            if (source.value == null) present = false;
            else if (keys == null) {
                root = source;
                present = true;
            } else {
                val tag = source.encoded();
                if (tag == null) return;
                nested = descend(tag, keys, 1);
                present = nested != null;
            }
        }

        private @Nullable Tag tag() {
            return root == null ? nested : root.encoded();
        }

        private @Nullable String text() {
            if (text == null && Boolean.TRUE.equals(present)) text = string(tag());
            return text;
        }
    }

    private static @Nullable DataComponentType<?> type(@NonNull String id) {
        val key = Identifier.tryParse(id);
        return key == null ? null : BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(key);
    }

    private @NonNull Source<?> source(@NonNull DataComponentType<?> type) {
        if (firstSource == null) firstSource = readSource(type);
        if (firstSource.type == type) return firstSource;
        if (sources == null) sources = new HashMap<>(4);
        return sources.computeIfAbsent(type, this::readSource);
    }

    private <T> @NonNull Source<?> readSource(@NonNull DataComponentType<T> type) {
        if (type == DataComponents.CUSTOM_NAME) return new Source<>(DataComponents.CUSTOM_NAME, readName());
        if (type == DataComponents.LORE) return new Source<>(DataComponents.LORE, readLore());
        return new Source<>(type, stack.get(type));
    }

    @RequiredArgsConstructor
    private final class Source<T> {
        private final @NonNull DataComponentType<T> type;
        private final @Nullable T value;
        private boolean attempted;
        private @Nullable Tag tag;

        private @Nullable Tag encoded() {
            if (!attempted && value != null) {
                attempted = true;
                tag = encode(type, value);
            }
            return tag;
        }
    }

    private <T> @Nullable Tag encode(@NonNull DataComponentType<T> type, @NonNull T value) {
        if (type == DataComponents.CUSTOM_DATA && value instanceof CustomData custom) return custom.copyTag();
        val codec = type.codec();
        if (codec == null) return null;
        try {
            val ops = registries.get().createSerializationContext(NbtOps.INSTANCE);
            return codec.encodeStart(ops, value).result().orElse(null);
        } catch (RuntimeException ignored) {
            // A modded component can be unavailable in this registry context.
            return null;
        }
    }

    static @Nullable Tag descend(@Nullable Tag value, @NonNull List<String> keys, int from) {
        for (int i = from; i < keys.size(); i++) {
            val key = keys.get(i);
            if (key.isEmpty()) return null;
            if (value instanceof CompoundTag compound) value = compound.get(key);
            else if (value instanceof CollectionTag list) {
                try {
                    int index = Integer.parseInt(key);
                    if (index < 0 || index >= list.size()) return null;
                    value = list.get(index);
                } catch (NumberFormatException ignored) {
                    return null;
                }
            } else return null;
        }
        return value;
    }

    static @Nullable String string(@Nullable Tag value) {
        if (value == null) return null;
        if (value instanceof NumericTag numeric) return numeric.box().toString();
        return value.asString().orElseGet(value::toString);
    }
}
