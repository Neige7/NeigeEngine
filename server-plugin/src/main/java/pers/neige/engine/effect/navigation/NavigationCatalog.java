package pers.neige.engine.effect.navigation;

import java.io.IOException;
import java.util.Set;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.NavigationStyle;

/** Build an entire public style catalog against the model presets from the same reload. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NavigationCatalog {
    private static final @NonNull Set<String> FIELDS = Set.of("arrow", "ground-line", "pointing", "model");

    public static @NonNull NbtCompound load(@NonNull ConfigurationSection entries, @NonNull NbtCompound presets) throws IOException {
        val ids = entries.getKeys(false);
        if (ids.size() > NavigationStyle.MAX_ENTRIES) throw new IOException("navigations/ 最多允许 128 个导航预设");
        val result = new NbtCompound();
        for (val id : ids) {
            val section = entries.getConfigurationSection(id);
            if (!NavigationStyle.validId(id) || section == null) throw new IOException("navigations/ 需要有效标识和配置节");
            val source = "navigations/ 中 " + id;
            for (val key : section.getKeys(false)) {
                if (!FIELDS.contains(key)) throw new IOException(source + " 含未知字段 " + key);
                if ((key.equals("arrow") || key.equals("ground-line")) && !section.isBoolean(key)) {
                    throw new IOException(source + " 的 " + key + " 必须是布尔值");
                }
            }
            boolean arrow = section.getBoolean("arrow", false);
            val pointing = section.get("pointing", "target");
            if (!arrow && section.contains("pointing")) throw new IOException(source + " 仅开启 arrow 时可指定 pointing");
            if (!("target".equals(pointing) || "turn".equals(pointing))) {
                throw new IOException(source + " 的 pointing 应为 target 或 turn");
            }
            if (section.contains("model") && !section.isString("model")) throw new IOException(source + " 的 model 应为字符串");
            val model = section.getString("model");
            try {
                val style = new NavigationStyle(arrow, section.getBoolean("ground-line", false), "turn".equals(pointing), model);
                if (model != null) {
                    val preset = presets.getCompound(model);
                    if (preset == null || !"model".equals(preset.getString("type", ""))) {
                        throw new IOException(source + " 的 model 必须引用已有的模型预设");
                    }
                }
                result.putCompound(id, style.data());
            } catch (IllegalArgumentException error) {
                throw new IOException(source + " 的 " + error.getMessage(), error);
            }
        }
        if (NbtCodec.encode(result).length > 64 * 1024) throw new IOException("navigations/ 导航预设合计超过 64 KiB");
        return result;
    }
}
