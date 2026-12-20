package pers.neige.engine.common.network;

import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;

/** Both action layers use the existing play-effect wire format. */
public record EffectAnchor(@NonNull String id, @NonNull NbtCompound data) {
    public static @Nullable EffectAnchor parse(@NonNull String action, @NonNull String content, @NonNull UUID self) {
        val args = content.trim().split("\\s+");
        if (args[0].isBlank()) return null;
        val data = new NbtCompound();
        try {
            if (action.equals("attach-effect") && args.length <= 2) {
                val target = args.length == 2 ? UUID.fromString(args[1]) : self;
                data.putString("target", target.toString());
            } else if (action.equals("play-effect-at") && args.length == 4) {
                for (int i = 0; i < 3; i++) {
                    double coordinate = Double.parseDouble(args[i + 1]);
                    if (!Double.isFinite(coordinate) || Math.abs(coordinate) > 30_000_000) return null;
                    data.putDouble("xyz".substring(i, i + 1), coordinate);
                }
            } else return null;
            return new EffectAnchor(args[0], data);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }
}
