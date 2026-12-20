package pers.neige.engine.common.gui;

import pers.neige.engine.common.nbt.NbtCompound;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Placement and lifetime data for a HUD or world-projected GUI. */
public record GuiOverlayData(
    String type,
    int hudX,
    int hudY,
    int entityId,
    double worldX,
    double worldY,
    double worldZ,
    double offsetX,
    double offsetY,
    double offsetZ,
    long durationTicks,
    boolean distanceScale,
    double scaleReferenceDistance,
    double scaleMinDistance,
    boolean throughWorld,
    String binding,
    String offsetMode,
    String orientation,
    double fixedYaw,
    double fixedPitch
) {
    /** Compatibility constructor used by the original HUD/world GUI API. */
    public GuiOverlayData(@Nullable String type, int hudX, int hudY, int entityId,
                          double worldX, double worldY, double worldZ,
                          double offsetX, double offsetY, double offsetZ,
                          long durationTicks, boolean distanceScale,
                          double scaleReferenceDistance, double scaleMinDistance,
                          boolean throughWorld) {
        this(type, hudX, hudY, entityId, worldX, worldY, worldZ, offsetX, offsetY, offsetZ,
            durationTicks, distanceScale, scaleReferenceDistance, scaleMinDistance, throughWorld,
            entityId >= 0 ? "entity" : "location", "absolute", "face-player", 0.0D, 0.0D);
    }

    public GuiOverlayData(@Nullable String type, int hudX, int hudY, int entityId,
                          double worldX, double worldY, double worldZ,
                          double offsetX, double offsetY, double offsetZ, long durationTicks,
                          boolean distanceScale, double scaleReferenceDistance, double scaleMinDistance,
                          boolean throughWorld, @Nullable String binding, @Nullable String offsetMode,
                          @Nullable String orientation, double fixedYaw, double fixedPitch) {
        this.type = type == null || type.isEmpty() ? "world" : type;
        val normalizedBinding = normalize(binding, entityId >= 0 ? "entity" : "location");
        val normalizedOffsetMode = normalize(offsetMode, "absolute");
        val normalizedOrientation = normalize(orientation, "face-player");
        this.hudX = hudX;
        this.hudY = hudY;
        this.entityId = entityId;
        this.worldX = worldX;
        this.worldY = worldY;
        this.worldZ = worldZ;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
        this.durationTicks = durationTicks;
        this.distanceScale = distanceScale;
        this.scaleReferenceDistance = scaleReferenceDistance;
        this.scaleMinDistance = scaleMinDistance;
        this.throughWorld = throughWorld;
        this.binding = normalizedBinding;
        this.offsetMode = "relative".equals(normalizedOffsetMode) ? "relative" : "absolute";
        this.orientation = "fixed".equals(normalizedOrientation) ? "fixed" : "face-player";
        this.fixedYaw = finite(fixedYaw, 0.0D);
        this.fixedPitch = finite(fixedPitch, 0.0D);
    }

    @NonNull
    public NbtCompound toNbt() {
        val tag = new NbtCompound();
        if (!"world".equals(type)) tag.putString("type", type);
        if (hudX != 0) tag.putInt("x", hudX);
        if (hudY != 0) tag.putInt("y", hudY);
        if (entityId != -1) tag.putInt("entity-id", entityId);
        if (worldX != 0.0D) tag.putDouble("world-x", worldX);
        if (worldY != 0.0D) tag.putDouble("world-y", worldY);
        if (worldZ != 0.0D) tag.putDouble("world-z", worldZ);
        if (offsetX != 0.0D) tag.putDouble("offset-x", offsetX);
        if (offsetY != 0.0D) tag.putDouble("offset-y", offsetY);
        if (offsetZ != 0.0D) tag.putDouble("offset-z", offsetZ);
        if (durationTicks != 0L) tag.putLong("duration-ticks", durationTicks);
        if (distanceScale) tag.putBoolean("distance-scale", true);
        if (scaleReferenceDistance != 1.0D) tag.putDouble("distance-scale-reference-distance", scaleReferenceDistance);
        if (scaleMinDistance != 5.0D) tag.putDouble("distance-scale-min-distance", scaleMinDistance);
        if (!throughWorld) tag.putBoolean("through-world", false);
        if (!"location".equals(binding)) tag.putString("binding", binding);
        if (!"absolute".equals(offsetMode)) tag.putString("offset-mode", offsetMode);
        if (!"face-player".equals(orientation)) tag.putString("orientation", orientation);
        if ("fixed".equals(orientation) && fixedYaw != 0.0D) tag.putDouble("fixed-yaw", fixedYaw);
        if ("fixed".equals(orientation) && fixedPitch != 0.0D) tag.putDouble("fixed-pitch", fixedPitch);
        return tag;
    }

    @NonNull
    public static GuiOverlayData fromNbt(@Nullable NbtCompound tag) {
        if (tag == null) return new GuiOverlayData("world", 0, 0, -1, 0, 0, 0, 0, 0, 0, 0, false, 1, 5, true);
        int entityId = tag.getInt("entity-id", -1);
        return new GuiOverlayData(
            tag.getString("type", "world"), tag.getInt("x", 0), tag.getInt("y", 0), entityId,
            tag.getDouble("world-x", 0), tag.getDouble("world-y", 0), tag.getDouble("world-z", 0),
            tag.getDouble("offset-x", 0), tag.getDouble("offset-y", 0), tag.getDouble("offset-z", 0),
            Math.max(0, tag.getLong("duration-ticks", 0)), tag.getBoolean("distance-scale", false),
            positive(tag.getDouble("distance-scale-reference-distance", 1), 1),
            Math.max(positive(tag.getDouble("distance-scale-reference-distance", 1), 1),
                positive(tag.getDouble("distance-scale-min-distance", 5), 5)),
            tag.getBoolean("through-world", true),
            tag.getString("binding", entityId >= 0 ? "entity" : "location"),
            tag.getString("offset-mode", "absolute"), tag.getString("orientation", "face-player"),
            tag.getDouble("fixed-yaw", 0), tag.getDouble("fixed-pitch", 0)
        );
    }

    public boolean entityBound() {
        return "entity".equals(binding) && entityId >= 0;
    }

    @Override
    @NonNull
    public String type() {
        return type;
    }

    @Override
    @NonNull
    public String binding() {
        return binding;
    }

    @Override
    @NonNull
    public String offsetMode() {
        return offsetMode;
    }

    @Override
    @NonNull
    public String orientation() {
        return orientation;
    }

    @NonNull
    private static String normalize(@Nullable String value, @NonNull String fallback) {
        if (value == null || value.isBlank()) return fallback;
        return value.trim().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    }

    private static double positive(double value, double fallback) {
        return Double.isFinite(value) && value > 0 ? value : fallback;
    }

    private static double finite(double value, double fallback) {
        return Double.isFinite(value) ? value : fallback;
    }
}
