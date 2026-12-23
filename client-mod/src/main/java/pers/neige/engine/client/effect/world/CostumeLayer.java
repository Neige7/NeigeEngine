package pers.neige.engine.client.effect.world;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.common.item.CostumeCommand;

/** Prepare the view key and split texture channels from bone colors once per equip. */
record CostumeLayer(@NonNull String slot, int order, boolean custom, @NonNull String view,
                    @NonNull Map<String, Integer> bones, @NonNull RgbDye dye) {
    private static final @NonNull Comparator<CostumeLayer> ORDER = Comparator.comparingInt(CostumeLayer::order)
        .thenComparing(CostumeLayer::slot);

    static boolean put(@NonNull Map<String, CostumeLayer> slots, @NonNull CostumeCommand command) {
        boolean insert = command.custom() && !slots.containsKey(command.slot());
        if (insert && slots.size() >= 32 && slots.values().stream().filter(CostumeLayer::custom).count() >= 32)
            return false;
        val colors = command.dyes();
        var bones = colors;
        if (colors.containsKey("@r") || colors.containsKey("@g") || colors.containsKey("@b")) {
            val filtered = new HashMap<>(colors);
            filtered.keySet().removeIf(key -> key.startsWith("@"));
            bones = Map.copyOf(filtered);
        }
        slots.put(command.slot(), new CostumeLayer(command.slot(), command.layer(), command.custom(),
            command.view(), bones, RgbDye.from(colors)));
        if (insert && slots.size() > 1) {
            val sorted = new ArrayList<>(slots.values());
            sorted.sort(ORDER);
            slots.clear();
            for (val layer : sorted) slots.put(layer.slot(), layer);
        }
        return true;
    }
}
