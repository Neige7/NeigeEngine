package pers.neige.engine.user;

import java.util.UUID;
import lombok.Getter;
import lombok.NonNull;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.data.GuiDefinition;

/** Server-side lifetime and variables for one HUD/world GUI instance. */
@Getter
public final class GuiOverlaySession extends GuiInstance {
    public final @NonNull String overlayId;
    public final @Nullable UUID worldId;
    public final int entityId;
    public final double worldX;
    public final double worldY;
    public final double worldZ;
    public final double offsetX;
    public final double offsetY;
    public final double offsetZ;
    public final long durationTicks;
    public final boolean distanceScale;
    public final double scaleReferenceDistance;
    public final double scaleMinDistance;
    public final boolean throughWorld;
    public final @NonNull String binding;
    public final @NonNull String offsetMode;
    public final @NonNull String orientation;
    public final double fixedYaw;
    public final double fixedPitch;

    public GuiOverlaySession(@NonNull String overlayId, @NonNull String type, @NonNull Player player,
                      @NonNull GuiDefinition definition,
                      int entityId, double worldX, double worldY, double worldZ,
                      double offsetX, double offsetY, double offsetZ, long durationTicks,
                      boolean distanceScale, double scaleReferenceDistance, double scaleMinDistance,
                      boolean throughWorld) {
        this(overlayId, type, player, definition, entityId, worldX, worldY, worldZ,
            offsetX, offsetY, offsetZ, durationTicks, distanceScale, scaleReferenceDistance,
            scaleMinDistance, throughWorld, entityId >= 0 ? "entity" : "location", "absolute",
            "face-player", 0.0D, 0.0D);
    }

    public GuiOverlaySession(@NonNull String overlayId, @NonNull String type, @NonNull Player player,
                      @NonNull GuiDefinition definition,
                      int entityId, double worldX, double worldY, double worldZ,
                      double offsetX, double offsetY, double offsetZ, long durationTicks,
                      boolean distanceScale, double scaleReferenceDistance, double scaleMinDistance,
                      boolean throughWorld, @NonNull String binding, @NonNull String offsetMode,
                      @NonNull String orientation,
                      double fixedYaw, double fixedPitch) {
        super(UUID.randomUUID().toString(), type, player, definition);
        this.overlayId = overlayId;
        this.worldId = "world".equals(type) ? player.getWorld().getUID() : null;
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
        this.binding = binding;
        this.offsetMode = offsetMode;
        this.orientation = orientation;
        this.fixedYaw = fixedYaw;
        this.fixedPitch = fixedPitch;
    }
}
