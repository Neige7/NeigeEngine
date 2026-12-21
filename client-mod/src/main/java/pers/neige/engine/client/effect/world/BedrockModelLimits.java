package pers.neige.engine.client.effect.world;

import com.google.gson.JsonArray;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Local limits only. A server's preset or resource pack cannot opt the client into a larger mesh. */
record BedrockModelLimits(int bones, int cubes) {
    private static final @NonNull Logger LOGGER = LoggerFactory.getLogger("NeigeEngine");

    static @NonNull BedrockModelLimits read(@NonNull Properties properties) {
        return new BedrockModelLimits(
            limit(properties, "neigeengine.bedrock.maxBones", 256, 1024),
            limit(properties, "neigeengine.bedrock.maxCubes", 2048, 8192));
    }

    private static int limit(@NonNull Properties properties, @NonNull String key, int fallback, int maximum) {
        val value = properties.getProperty(key);
        if (value == null) return fallback;
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed > 0 && parsed <= maximum) return parsed;
        } catch (NumberFormatException ignored) {
            // An invalid setting should not prevent loading unrelated client resources.
        }
        LOGGER.warn("Invalid {} (expected 1..{}), using {}", key, maximum, fallback);
        return fallback;
    }

    /** Count complete arrays before baking any faces, including cubes on child bones. */
    @NonNull Set<String> validate(@NonNull String resource, @NonNull JsonArray entries) {
        if (entries.size() > bones) throw invalid(resource, "bones=" + entries.size() + ", limit=" + bones);
        val names = new HashSet<String>();
        long total = 0;
        for (val item : entries) {
            val bone = item.getAsJsonObject();
            val name = bone.get("name").getAsString();
            if (!names.add(name)) {
                val label = name.substring(0, Math.min(80, name.length())).replaceAll("[\\p{Cc}\\p{Zl}\\p{Zp}]", "?");
                throw invalid(resource, "duplicate bone '" + label + "'");
            }
            if (bone.has("cubes")) total += bone.getAsJsonArray("cubes").size();
        }
        if (total > cubes) throw invalid(resource, "cubes=" + total + ", limit=" + cubes);
        if (total == 0) throw invalid(resource, "cubes=0, minimum=1");
        return Set.copyOf(names);
    }

    private static @NonNull IllegalArgumentException invalid(@NonNull String resource, @NonNull String reason) {
        val message = "Bedrock geometry " + resource + " - " + reason;
        // Callers record the exception type. Keep the asset diagnostic in the client log.
        LOGGER.warn(message);
        return new IllegalArgumentException(message);
    }
}
