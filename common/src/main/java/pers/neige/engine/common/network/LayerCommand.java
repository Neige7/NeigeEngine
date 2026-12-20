package pers.neige.engine.common.network;

import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtTag;

/** Shared bounds for entity-model layer-set and layer-clear. */
public record LayerCommand(@NonNull String bone, @NonNull String clip, int blendTicks, float speed, int durationTicks) {
    public static final int LIMIT = 8;

    public LayerCommand {
        if (bone.length() > 128 || clip.length() > 128 || !clip.isEmpty() && bone.isBlank()
            || blendTicks < 0 || blendTicks > 20 || !(speed >= 0.05f && speed <= 4)
            || durationTicks < 0 || durationTicks > 72000) throw new IllegalArgumentException("Invalid layer");
    }

    public static @Nullable LayerCommand parse(@NonNull String[] parts) {
        if (parts.length == 0) return null;
        try {
            if ("layer-clear".equals(parts[0]) && parts.length <= 2) {
                return new LayerCommand(parts.length == 2 ? parts[1] : "", "", 0, 1, 0);
            }
            if (!"layer-set".equals(parts[0]) || parts.length < 3 || parts.length > 6) return null;
            val blend = parts.length >= 4 ? Integer.parseInt(parts[3]) : 0;
            val speed = parts.length >= 5 ? Float.parseFloat(parts[4]) : 1f;
            return new LayerCommand(parts[1], parts[2], blend, speed, parts.length == 6 ? Integer.parseInt(parts[5]) : 0);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    public record Controller(@NonNull String bone, @NonNull NbtCompound states, @Nullable NbtCompound weapons,
                             int blendTicks, float speed) {
        public @NonNull LayerCommand play(@NonNull String name) {
            return new LayerCommand(bone, name, blendTicks, speed, 0);
        }
    }

    public static @NonNull List<Controller> controllers(@NonNull NbtCompound preset) {
        if (!preset.contains("animation-layers")) return List.of();
        val definitions = preset.getCompound("animation-layers");
        if (definitions == null || definitions.values().size() > LIMIT) throw new IllegalArgumentException("Layer limit");
        val result = new ArrayList<Controller>();
        for (val bone : definitions.values().keySet()) {
            val entry = definitions.getCompound(bone);
            val states = entry == null ? null : entry.getCompound("state-clips");
            if (states == null || !states.contains("idle")) throw new IllegalArgumentException("Missing idle state");
            val weapons = entry.getCompound("weapon-clips");
            if (weapons == null && entry.contains("weapon-clips")) throw new IllegalArgumentException("Expected weapons");
            val controller = new Controller(bone, states, weapons,
                Integer.parseInt(entry.getString("blend-ticks", "0")), Float.parseFloat(entry.getString("speed", "1")));
            validate(states, controller);
            if (weapons != null) for (val key : weapons.values().keySet()) validate(weapons.getCompound(key), controller);
            result.add(controller);
        }
        return List.copyOf(result);
    }

    private static void validate(@Nullable NbtCompound names, @NonNull Controller controller) {
        if (names == null) throw new IllegalArgumentException("Expected clip map");
        for (val entry : names.values().entrySet()) {
            val name = names.getString(entry.getKey(), "");
            if (entry.getValue().type() != NbtTag.Type.STRING || name.isBlank()) {
                throw new IllegalArgumentException("Missing clip");
            }
            controller.play(name);
        }
    }
}
