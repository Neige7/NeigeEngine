package pers.neige.engine.client.effect.world;

import java.util.Properties;
import lombok.NonNull;

/** Client startup settings only. Presets and animation files cannot raise these budgets. */
public record BedrockEventLimits(int events, int perModel, int total) {
    private static final int PER_MODEL = 16;
    private static final int TOTAL = 32;
    public static final @NonNull BedrockEventLimits CLIENT = read(System.getProperties());

    static @NonNull BedrockEventLimits read(@NonNull Properties properties) {
        return new BedrockEventLimits(
            BedrockModelLimits.limit(properties, "neigeengine.bedrock.maxAnimationEvents", 128, 512),
            BedrockModelLimits.limit(properties, "neigeengine.bedrock.maxParticleChildrenPerModel", PER_MODEL, 512),
            BedrockModelLimits.limit(properties, "neigeengine.bedrock.maxParticleChildren", TOTAL, 1024));
    }

    // All children count toward both budgets. Only particles can use additional slots.
    boolean accepts(@NonNull String type, int siblings, int active) {
        if (siblings >= perModel || active >= total) return false;
        return "particle".equals(type) || (siblings < PER_MODEL && active < TOTAL);
    }
}
