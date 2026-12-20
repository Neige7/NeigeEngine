package pers.neige.engine.effect.catalog;

import java.io.IOException;
import java.util.function.Function;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import pers.neige.engine.effect.EffectManager;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.variable.ClientNodeSpec;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ClientNodeCatalog {
    public static @NonNull NbtCompound load(@NonNull ConfigurationSection entries) throws IOException {
        val result = new NbtCompound();
        for (val id : entries.getKeys(false)) {
            val node = entries.getConfigurationSection(id);
            if (node == null || node.contains("enabled") && !node.isBoolean("enabled")) {
                throw new IOException("client-nodes/ 中 " + id + " 需要配置段，enabled 应为布尔值");
            }
            if (!node.getBoolean("enabled", true)) continue;
            if (result.values().size() >= ClientNodeSpec.LIMIT) throw new IOException("client-nodes/ 最多启用 128 项");
            try {
                val data = EffectManager.publicData(node);
                ClientNodeSpec.compile(id, data.toJava(), Function.identity());
                result.putCompound(id, data);
            } catch (IllegalArgumentException invalid) {
                throw new IOException("client-nodes/ 中 " + id + " 的标识、字段或参数树无效", invalid);
            }
        }
        return result;
    }
}
