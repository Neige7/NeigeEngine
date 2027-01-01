package pers.neige.engine.common.gui;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Native editors index strings in UTF-16 units. Keep the same limits on both sides. */
public record GuiInputData(boolean multiline, int maxLength, boolean bordered, @Nullable Integer textColor,
                           @NonNull String placeholder, int placeholderColor, int offsetX, int offsetY,
                           @Nullable Submit submitOnEnter, boolean clearOnSubmit, boolean trimNonblank) {
    private static final int HINT_COLOR = 0xFFAAAAAA;

    public GuiInputData(boolean multiline, int maxLength) {
        this(multiline, maxLength, true, null, "", HINT_COLOR, 0, 0, null, false, false);
    }

    public record Submit(@NonNull List<?> actions, @Nullable String condition, boolean unfocused) {
        public Submit {
            actions = List.copyOf(actions);
            if (actions.isEmpty() || condition != null && condition.isBlank()) {
                throw new IllegalArgumentException("submit-on-enter 动作和显式条件不可为空");
            }
        }

        private static @Nullable Submit parse(@Nullable Object source) {
            if (source == null || Boolean.FALSE.equals(source)) return null;
            String condition = null;
            boolean unfocused = false;
            if (source instanceof Map<?, ?> map && !map.containsKey("type") && map.containsKey("actions")) {
                unfocused = flag(map.get("unfocused"), false);
                if (map.containsKey("condition")) {
                    if (!(map.get("condition") instanceof String script)) {
                        throw new IllegalArgumentException("condition 必须为条件字符串");
                    }
                    condition = script;
                }
                source = map.get("actions");
            }
            if (source == null) throw new IllegalArgumentException("submit-on-enter 缺少动作");
            List<?> actions = source instanceof List<?> list ? list : List.of(source);
            for (val action : actions) {
                if (action instanceof Map<?, ?> map && "post".equalsIgnoreCase(String.valueOf(map.get("type")))
                    && (map.containsKey("condition") || map.containsKey("unfocused"))) {
                    throw new IllegalArgumentException("submit-on-enter 的 condition 和 unfocused 必须与 actions 同级，不能放在 post 动作内");
                }
                if (!(action instanceof String text && !text.isBlank() || action instanceof Map<?, ?> m && !m.isEmpty())) {
                    throw new IllegalArgumentException("submit-on-enter 必须是客户端动作或动作列表");
                }
            }
            return new Submit(actions, condition, unfocused);
        }
    }

    public GuiInputData {
        if (maxLength < 1 || maxLength > 4096) throw new IllegalArgumentException("max-length 必须为 1..4096 的整数");
    }

    public static boolean isInput(@NonNull String type) {
        return "input".equals(type) || "textbox".equals(type) || "textarea".equals(type);
    }

    public static @NonNull GuiInputData read(@NonNull String type, @Nullable Object limit) {
        val multiline = "textarea".equals(type);
        if (limit == null) return new GuiInputData(multiline, multiline ? 1024 : 32);
        if (!(limit instanceof Number number) || number.doubleValue() != number.intValue()) {
            throw new IllegalArgumentException("max-length 必须为整数");
        }
        return new GuiInputData(multiline, number.intValue());
    }

    /** The same reader validates YAML and the optional values in a version 1 component. */
    public static @NonNull GuiInputData readOptions(@NonNull String type, @NonNull Function<String, Object> get) {
        val base = read(type, get.apply("max-length"));
        val hint = get.apply("placeholder");
        val offset = get.apply("placeholder-offset");
        int x = 0, y = 0;
        if (offset instanceof Map<?, ?> map) {
            x = coordinate(map.get("x"));
            y = coordinate(map.get("y"));
        } else if (offset instanceof List<?> list && list.size() == 2) {
            x = coordinate(list.get(0));
            y = coordinate(list.get(1));
        } else if (offset != null) throw new IllegalArgumentException("placeholder-offset 需要 x、y 坐标");
        val color = get.apply("text-color");
        val hintColor = get.apply("placeholder-color");
        return new GuiInputData(base.multiline, base.maxLength, flag(get.apply("bordered"), true),
            color == null ? null : color(color), hint == null ? "" : hint.toString(),
            hintColor == null ? HINT_COLOR : color(hintColor), x, y,
            base.multiline ? null : Submit.parse(get.apply("submit-on-enter")),
            flag(get.apply("clear-on-submit"), false), flag(get.apply("trim-nonblank"), false));
    }

    /** Explicit max-length still requests the existing multi-editor capability, even at its default. */
    public @NonNull Map<String, Object> values(boolean explicitLimit) {
        val result = new LinkedHashMap<String, Object>();
        if (explicitLimit) result.put("max-length", maxLength);
        if (!bordered) result.put("bordered", false);
        if (textColor != null) result.put("text-color", wireColor(textColor));
        if (!placeholder.isEmpty()) result.put("placeholder", placeholder);
        if (placeholderColor != HINT_COLOR) result.put("placeholder-color", wireColor(placeholderColor));
        if (offsetX != 0 || offsetY != 0) result.put("placeholder-offset", List.of(offsetX, offsetY));
        if (submitOnEnter != null) {
            val submit = new LinkedHashMap<String, Object>();
            submit.put("actions", submitOnEnter.actions);
            if (submitOnEnter.condition != null) submit.put("condition", submitOnEnter.condition);
            if (submitOnEnter.unfocused) submit.put("unfocused", true);
            result.put("submit-on-enter", submit);
            if (clearOnSubmit) result.put("clear-on-submit", true);
            if (trimNonblank) result.put("trim-nonblank", true);
        }
        return result;
    }

    private static boolean flag(@Nullable Object value, boolean fallback) {
        if (value == null) return fallback;
        if (value instanceof Boolean flag) return flag;
        throw new IllegalArgumentException("输入框开关必须是布尔值");
    }

    private static int coordinate(@Nullable Object value) {
        if (value == null) return 0;
        if (value instanceof Number n && n.doubleValue() == n.intValue()) return n.intValue();
        throw new IllegalArgumentException("placeholder-offset 坐标必须为整数");
    }

    private static @NonNull Object wireColor(int color) {
        // Integers without alpha are RGB. Preserve an explicit zero alpha in the hex form.
        return color >>> 24 == 0 ? String.format("#%08X", color) : color;
    }

    private static int color(@NonNull Object value) {
        if (value instanceof String hex && hex.matches("#[a-fA-F0-9]{6}([a-fA-F0-9]{2})?")) {
            return Integer.parseUnsignedInt(hex.substring(1), 16) | (hex.length() == 7 ? 0xFF000000 : 0);
        }
        if (value instanceof Number n && n.doubleValue() == n.longValue()
            && n.longValue() >= Integer.MIN_VALUE && n.longValue() <= 0xFFFFFFFFL) {
            return n.intValue() | (n.intValue() >>> 24 == 0 ? 0xFF000000 : 0);
        }
        throw new IllegalArgumentException("输入框颜色必须为整数、#RRGGBB 或 #AARRGGBB");
    }

    public @NonNull String normalize(@NonNull String text) {
        val value = multiline ? text.replace("\r\n", "\n").replace('\r', '\n')
            : text.replace("\r", "").replace("\n", "");
        if (value.length() <= maxLength) return value;
        val end = Character.isHighSurrogate(value.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
        return value.substring(0, end);
    }
}
