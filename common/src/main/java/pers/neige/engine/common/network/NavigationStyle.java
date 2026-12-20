package pers.neige.engine.common.network;

import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;

/** One explicitly selected navigation preset. A null model selects the built-in arrow. */
public record NavigationStyle(boolean arrow, boolean groundLine, boolean turn, @Nullable String model) {
    public static final int MAX_ENTRIES = 128;

    public NavigationStyle {
        if (!arrow && !groundLine) throw new IllegalArgumentException("arrow 与 ground-line 至少应开启一项");
        if (!arrow && (turn || model != null)) throw new IllegalArgumentException("仅开启 arrow 时可指定 pointing 或 model");
        if (model != null && !validId(model)) throw new IllegalArgumentException("model 应为 1 至 128 个字符的模型标识，不能含空白或控制符");
    }

    /** Literal ID used both in the catalog and as a single action argument. */
    public static boolean validId(@Nullable String id) {
        if (id == null || id.isEmpty() || id.length() > 128) return false;
        for (int i = 0; i < id.length();) {
            int c = id.codePointAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c) || Character.isISOControl(c)
                || c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE) return false;
            i += Character.charCount(c);
        }
        return true;
    }

    /** A fresh compound with both switches and only the applicable arrow fields. */
    public @NonNull NbtCompound data() {
        val data = new NbtCompound().putBoolean("arrow", arrow).putBoolean("ground-line", groundLine);
        if (arrow) data.putString("pointing", turn ? "turn" : "target");
        if (model != null) data.putString("model", model);
        return data;
    }

    /** Accept only the exact wire format emitted by data(), without numeric or text coercion. */
    public static @Nullable NavigationStyle read(@Nullable NbtCompound data) {
        if (data == null) return null;
        val arrow = data.get("arrow");
        val line = data.get("ground-line");
        if (arrow == null || !(arrow.value() instanceof Byte a) || a < 0 || a > 1
            || line == null || !(line.value() instanceof Byte g) || g < 0 || g > 1) return null;
        if (a == 0) return g == 1 && data.values().size() == 2 ? new NavigationStyle(false, true, false, null) : null;
        val pointing = data.get("pointing");
        if (pointing == null || !("target".equals(pointing.value()) || "turn".equals(pointing.value()))) return null;
        val model = data.get("model");
        if (data.values().size() != (model == null ? 3 : 4) || model != null && !(model.value() instanceof String)) return null;
        try {
            return new NavigationStyle(true, g == 1, "turn".equals(pointing.value()), model == null ? null : (String) model.value());
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }
}
