package pers.neige.engine.effect.catalog;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.effect.PlayerAccess;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.common.network.EnvironmentPreset;
import pers.neige.engine.common.network.ScreenShader;

public record EnvironmentAccess(@NonNull Map<String, Rule> rules) {
    public record Rule(@Nullable PlayerAccess condition, int features, int extraFeatures) {}

    public static @NonNull EnvironmentAccess compile(@NonNull NbtCompound effects, @NonNull PlayerAccess.Compiler compiler) throws IOException {
        val rules = new HashMap<String, Rule>();
        for (val id : effects.values().keySet()) {
            val preset = effects.getCompound(id);
            if (preset == null) continue;
            val type = preset.getString("type", "");
            if ("gif".equals(type)) {
                int facing = "fixed".equals(preset.getString("facing", "")) ? ClientCapabilities.WORLD_GIF_FACING : 0;
                rules.put(id, new Rule(null, ClientCapabilities.WORLD_MOTION, facing));
                continue;
            }
            if ("trail".equals(type) && preset.contains("locator")) {
                if (!(preset.get("locator").value() instanceof String locator) || locator.isBlank()) {
                    throw new IOException("轨迹 " + id + " 的 locator 应为非空定位器名称");
                }
                rules.put(id, new Rule(null, ClientCapabilities.WORLD_MOTION | ClientCapabilities.LOCATOR_TRAILS, 0));
                continue;
            }
            if (!"environment".equals(type) && !"screen".equals(type)) continue;
            try {
                int features;
                if ("environment".equals(type)) {
                    val environment = EnvironmentPreset.parse(preset);
                    features = ClientCapabilities.ENVIRONMENT;
                    if (!environment.skybox().isEmpty()) features |= ClientCapabilities.SKY_RENDER;
                } else {
                    features = ClientCapabilities.SCREEN_EFFECTS;
                    if (preset.contains("shader")) {
                        ScreenShader.parse(preset);
                        features |= ClientCapabilities.SKY_RENDER;
                    }
                }
                val condition = preset.remove("condition");
                val permission = preset.remove("permission");
                val access = PlayerAccess.load("effectId", id, condition == null ? null : condition.value(),
                    permission == null ? null : permission.value(), compiler);
                rules.put(id, new Rule(access, features, 0));
            } catch (IllegalArgumentException invalid) {
                throw new IOException("场景预设 " + id + " 的 " + type + " 配置不正确，请检查天气、时间、雾效、天空贴图、着色器、时长和权限。", invalid);
            }
        }
        return new EnvironmentAccess(Map.copyOf(rules));
    }

    public boolean allows(@NonNull String id, @NonNull ClientLink link, int extra, @NonNull Predicate<PlayerAccess> permitted) {
        val rule = rules.get(id);
        return rule == null || (link.supports(rule.features)
            && (rule.extraFeatures == 0 || ClientCapabilities.supportsExtra(extra, rule.extraFeatures))
            && (rule.condition == null || permitted.test(rule.condition)));
    }

    public @NonNull NbtCompound visible(@NonNull NbtCompound effects, @NonNull ClientLink link, int extra,
                                 @NonNull Predicate<PlayerAccess> permitted) {
        if (rules.isEmpty()) return effects;
        val result = new NbtCompound();
        effects.values().forEach((id, value) -> {
            if (allows(id, link, extra, permitted)) result.putTag(id, value);
        });
        return result;
    }
}
