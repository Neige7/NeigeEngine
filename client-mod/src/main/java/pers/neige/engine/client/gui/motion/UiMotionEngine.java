package pers.neige.engine.client.gui.motion;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.gui.GuiComponentTransform;

/**
 * Frame-clock UI animation engine driven by {@link System#nanoTime()}.
 * Supports declarative scalar channels ({@code smooth}, {@code trail}, {@code pulse})
 * and component transform tweens ({@code open}, {@code hover}, {@code leave}).
 */
public final class UiMotionEngine {
    private final @NonNull Map<String, ScalarChannel> scalars = new LinkedHashMap<>();
    private final @NonNull Map<String, ComponentMotion> components = new LinkedHashMap<>();
    private final @NonNull Map<String, HoverMeter> hoverMeters = new LinkedHashMap<>();
    private long openedAtNanos;
    private double frameMs;

    public UiMotionEngine(@Nullable Map<String, Object> config) {
        this.openedAtNanos = System.nanoTime();
        if (config != null) loadConfig(config);
    }

    public void resetOpenClock() {
        this.openedAtNanos = System.nanoTime();
        frameMs = 0;
        hoverMeters.clear();
        for (ScalarChannel channel : scalars.values()) channel.reset();
        for (ComponentMotion cm : components.values()) cm.resetOpen();
    }

    @SuppressWarnings("unchecked")
    private void loadConfig(@NonNull Map<String, Object> root) {
        Object chObj = root.get("channels");
        if (chObj instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getValue() instanceof Map<?, ?> spec) {
                    String name = String.valueOf(entry.getKey());
                    scalars.put(name, parseChannel((Map<String, Object>) spec));
                }
            }
        }
        Object compObj = root.get("components");
        if (compObj instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getValue() instanceof Map<?, ?> spec) {
                    String id = String.valueOf(entry.getKey());
                    components.put(id, parseComponentMotion(id, (Map<String, Object>) spec));
                }
            }
        }
    }

    public void tickFrame(long nowNanos, @Nullable String hoveredId,
                          @NonNull Function<String, String> variableResolver) {
        frameMs = (nowNanos - openedAtNanos) / 1_000_000.0;
        for (ScalarChannel channel : scalars.values()) {
            channel.update(frameMs, variableResolver);
        }
        String hovered = hoveredId == null ? "" : hoveredId;
        for (ComponentMotion cm : components.values()) {
            cm.update(frameMs, hovered);
        }
    }

    /** Returns the current animated scalar value for a channel (or sub-property like {@code ch.delta}). */
    public float value(@NonNull String key, float fallback) {
        int dot = key.indexOf('.');
        String name = dot < 0 ? key : key.substring(0, dot);
        String prop = dot < 0 ? "" : key.substring(dot + 1);
        ScalarChannel ch = scalars.get(name);
        if (ch == null) return fallback;
        return switch (prop) {
            case "target" -> ch.target;
            case "delta" -> ch.delta;
            case "delta-alpha" -> ch.deltaAlpha;
            case "delta-offset" -> ch.deltaOffset;
            case "active" -> ch.trailActive ? 1.0F : 0.0F;
            default -> ch.shown;
        };
    }

    /** Smoothly tracks a 0..1 hover blend for any interactive component (e.g. slots). */
    public float hoverProgress(@NonNull String componentId, boolean isHovered, long durationMs) {
        HoverMeter meter = hoverMeters.computeIfAbsent(componentId, id -> new HoverMeter(Math.max(1L, durationMs)));
        meter.update(frameMs, isHovered);
        return meter.shown;
    }

    public boolean isHiddenByMotion(@NonNull String componentId) {
        ComponentMotion cm = components.get(componentId);
        return cm != null && cm.hiddenAfterOpen;
    }

    public @NonNull GuiComponentTransform applyTransform(@NonNull String componentId,
                                                         @NonNull GuiComponentTransform base) {
        ComponentMotion cm = components.get(componentId);
        if (cm == null) return base;
        return new GuiComponentTransform(
            base.x() + cm.curX,
            base.y() + cm.curY,
            base.scaleX() * cm.curScaleX,
            base.scaleY() * cm.curScaleY,
            base.rotation(),
            clamp01(base.alpha() * cm.curAlpha)
        );
    }

    private static @NonNull ScalarChannel parseChannel(@NonNull Map<String, Object> spec) {
        String type = str(spec.get("type"), "smooth").toLowerCase(Locale.ROOT);
        String source = str(spec.get("source"), "");
        String condVar = str(spec.get("condition-var"), "");
        double delayMs = Math.max(0.0, dbl(spec.get("delay-ms"), 0.0));
        double durationMs = Math.max(1.0, dbl(spec.get("duration-ms"), 160.0));
        double deltaMs = Math.max(1.0, dbl(spec.get("delta-ms"), 850.0));
        float min = (float) dbl(spec.get("min"), 0.45);
        float max = (float) dbl(spec.get("max"), 1.0);
        float idle = (float) dbl(spec.get("idle"), 1.0);
        double periodMs = Math.max(50.0, dbl(spec.get("period-ms"), 900.0));
        String mode = str(spec.get("mode"), "decrease").toLowerCase(Locale.ROOT);
        String easing = str(spec.get("easing"), "out-cubic").toLowerCase(Locale.ROOT);
        return new ScalarChannel(type, source, condVar, mode, easing,
            delayMs, durationMs, deltaMs, min, max, idle, periodMs);
    }

    @SuppressWarnings("unchecked")
    private static @NonNull ComponentMotion parseComponentMotion(@NonNull String id, @NonNull Map<String, Object> spec) {
        String triggerBy = str(spec.get("trigger-by"), id);
        TweenDef open = spec.get("open") instanceof Map<?, ?> m ? parseTween((Map<String, Object>) m, true) : null;
        TweenDef hover = spec.get("hover") instanceof Map<?, ?> m ? parseTween((Map<String, Object>) m, false) : null;
        TweenDef leave = spec.get("leave") instanceof Map<?, ?> m ? parseTween((Map<String, Object>) m, false) : null;
        return new ComponentMotion(triggerBy, open, hover, leave);
    }

    private static @NonNull TweenDef parseTween(@NonNull Map<String, Object> m, boolean isOpen) {
        return new TweenDef(
            Math.max(0.0, dbl(m.get("delay-ms"), 0.0)),
            Math.max(1.0, dbl(m.get("duration-ms"), isOpen ? 180.0 : 110.0)),
            str(m.get("easing"), "out-cubic").toLowerCase(Locale.ROOT),
            (float) dbl(m.get("from-alpha"), dbl(m.get("alpha"), 1.0)),
            (float) dbl(m.get("to-alpha"), dbl(m.get("alpha"), 1.0)),
            (float) dbl(m.get("from-x"), dbl(m.get("x"), 0.0)),
            (float) dbl(m.get("to-x"), dbl(m.get("x"), 0.0)),
            (float) dbl(m.get("from-y"), dbl(m.get("y"), 0.0)),
            (float) dbl(m.get("to-y"), dbl(m.get("y"), 0.0)),
            (float) dbl(m.get("from-scale-x"), dbl(m.get("scale-x"), 1.0)),
            (float) dbl(m.get("to-scale-x"), dbl(m.get("scale-x"), 1.0)),
            (float) dbl(m.get("from-scale-y"), dbl(m.get("scale-y"), 1.0)),
            (float) dbl(m.get("to-scale-y"), dbl(m.get("scale-y"), 1.0)),
            bool(m.get("hide-after"), false)
        );
    }

    public static float ease(@NonNull String kind, float t) {
        float c = clamp01(t);
        return switch (kind) {
            case "linear" -> c;
            case "out-quad" -> 1.0F - (1.0F - c) * (1.0F - c);
            case "in-out-cubic" -> c < 0.5F ? 4.0F * c * c * c : 1.0F - (float) Math.pow(-2.0F * c + 2.0F, 3.0) * 0.5F;
            case "core-pulse" -> c < 0.14F ? 0.1F + 9.142857F * c : 1.38F - 0.44186F * (c - 0.14F);
            default -> {
                float inv = 1.0F - c;
                yield 1.0F - inv * inv * inv;
            }
        };
    }

    private static final class ScalarChannel {
        final @NonNull String type, source, condVar, mode, easing;
        final double delayMs, durationMs, deltaMs, periodMs;
        final float min, max, idle;
        boolean initialized;
        float from, target, shown, delta, deltaAlpha, deltaOffset;
        double changedAtMs, deltaAtMs;
        boolean trailActive;

        ScalarChannel(@NonNull String type, @NonNull String source, @NonNull String condVar, @NonNull String mode, @NonNull String easing,
                      double delayMs, double durationMs, double deltaMs,
                      float min, float max, float idle, double periodMs) {
            this.type = type;
            this.source = source;
            this.condVar = condVar;
            this.mode = mode;
            this.easing = easing;
            this.delayMs = delayMs;
            this.durationMs = durationMs;
            this.deltaMs = deltaMs;
            this.min = min;
            this.max = max;
            this.idle = idle;
            this.periodMs = periodMs;
            reset();
        }

        void reset() {
            initialized = trailActive = false;
            from = target = delta = deltaAlpha = deltaOffset = 0;
            shown = "pulse".equals(type) ? idle : 0;
        }

        void update(double nowMs, @NonNull Function<String, String> vars) {
            if ("pulse".equals(type)) {
                boolean active = condVar.isEmpty() || "true".equalsIgnoreCase(vars.apply(condVar));
                if (active) {
                    double wave = 0.5 + 0.5 * Math.sin(nowMs * (Math.PI * 2.0) / periodMs);
                    shown = (float) (min + (max - min) * wave);
                } else {
                    shown = idle;
                }
                return;
            }
            String raw = vars.apply(source);
            if (raw == null || raw.isBlank()) return;
            float next;
            try {
                next = Float.parseFloat(raw.trim());
                if (!Float.isFinite(next)) return;
            } catch (NumberFormatException ignored) {
                return;
            }
            if (!initialized) {
                initialized = true;
                from = next;
                target = next;
                shown = next;
                changedAtMs = nowMs;
                deltaAtMs = -100000.0;
                return;
            }
            if (Math.abs(next - target) > 0.0005F) {
                float diff = next - target;
                delta = diff > 0.0F ? 1.0F : -1.0F;
                deltaAtMs = nowMs;
                if ("trail".equals(type)) {
                    boolean shouldTrail = "decrease".equals(mode) ? next < target
                        : ("increase".equals(mode) ? next > target : true);
                    if (shouldTrail) {
                        from = shown;
                        target = next;
                        changedAtMs = nowMs;
                        trailActive = true;
                    } else {
                        from = next;
                        target = next;
                        shown = next;
                        changedAtMs = nowMs;
                        trailActive = false;
                    }
                } else {
                    from = shown;
                    target = next;
                    changedAtMs = nowMs;
                }
            }
            double elapsed = nowMs - changedAtMs - delayMs;
            if (elapsed <= 0.0) {
                shown = from;
            } else if (elapsed >= durationMs) {
                shown = target;
                if ("trail".equals(type)) trailActive = false;
            } else {
                float p = ease(easing, (float) (elapsed / durationMs));
                shown = from + (target - from) * p;
            }
            double deltaElapsed = nowMs - deltaAtMs;
            if (delta != 0.0F && deltaElapsed >= 0.0 && deltaElapsed < deltaMs) {
                float dp = (float) (deltaElapsed / deltaMs);
                deltaAlpha = 1.0F - dp;
                deltaOffset = (delta > 0.0F ? -1.0F : 1.0F) * (dp * 4.0F);
            } else {
                deltaAlpha = 0.0F;
                deltaOffset = 0.0F;
            }
        }
    }

    private record TweenDef(double delayMs, double durationMs, @NonNull String easing,
                            float fromAlpha, float toAlpha,
                            float fromX, float toX, float fromY, float toY,
                            float fromScaleX, float toScaleX,
                            float fromScaleY, float toScaleY, boolean hideAfter) {
    }

    private static final class ComponentMotion {
        final @NonNull String triggerBy;
        final @Nullable TweenDef open, hover, leave;
        boolean hiddenAfterOpen;
        boolean wasHovered;
        double hoverChangedAtMs = -100000.0;
        float startAlpha = 1.0F, startX, startY, startScaleX = 1.0F, startScaleY = 1.0F;
        float curAlpha = 1.0F, curX, curY, curScaleX = 1.0F, curScaleY = 1.0F;

        ComponentMotion(@NonNull String triggerBy, @Nullable TweenDef open, @Nullable TweenDef hover, @Nullable TweenDef leave) {
            this.triggerBy = triggerBy;
            this.open = open;
            this.hover = hover;
            this.leave = leave;
            resetOpen();
        }

        void resetOpen() {
            hiddenAfterOpen = false;
            wasHovered = false;
            hoverChangedAtMs = -100000.0;
            curAlpha = curScaleX = curScaleY = 1;
            curX = curY = 0;
            if (leave != null && open == null) {
                curAlpha = leave.toAlpha;
                curX = leave.toX;
                curY = leave.toY;
                curScaleX = leave.toScaleX;
                curScaleY = leave.toScaleY;
            } else if (open != null) {
                curAlpha = open.fromAlpha;
                curX = open.fromX;
                curY = open.fromY;
                curScaleX = open.fromScaleX;
                curScaleY = open.fromScaleY;
            }
        }

        void update(double nowMs, @NonNull String hoveredId) {
            if (open != null && open.hideAfter && nowMs >= open.delayMs + open.durationMs) hiddenAfterOpen = true;
            if (open != null && hoverChangedAtMs < 0) {
                double elapsed = nowMs - open.delayMs;
                if (elapsed <= 0.0) {
                    curAlpha = open.fromAlpha;
                    curX = open.fromX;
                    curY = open.fromY;
                    curScaleX = open.fromScaleX;
                    curScaleY = open.fromScaleY;
                } else if (elapsed >= open.durationMs) {
                    curAlpha = open.toAlpha;
                    curX = open.toX;
                    curY = open.toY;
                    curScaleX = open.toScaleX;
                    curScaleY = open.toScaleY;
                } else {
                    float p = ease(open.easing, (float) (elapsed / open.durationMs));
                    curAlpha = lerp(open.fromAlpha, open.toAlpha, p);
                    curX = lerp(open.fromX, open.toX, p);
                    curY = lerp(open.fromY, open.toY, p);
                    curScaleX = lerp(open.fromScaleX, open.toScaleX, p);
                    curScaleY = lerp(open.fromScaleY, open.toScaleY, p);
                }
            }
            if (hover != null || leave != null) {
                boolean isHovered = triggerBy.equals(hoveredId);
                if (isHovered != wasHovered) {
                    wasHovered = isHovered;
                    hoverChangedAtMs = nowMs;
                    startAlpha = curAlpha;
                    startX = curX;
                    startY = curY;
                    startScaleX = curScaleX;
                    startScaleY = curScaleY;
                }
                if (hoverChangedAtMs >= 0.0) {
                    TweenDef active = isHovered ? hover : leave;
                    TweenDef timing = active != null ? active : (isHovered ? leave : hover);
                    TweenDef end = active != null ? active : open;
                    double elapsed = nowMs - hoverChangedAtMs - timing.delayMs;
                    float p = elapsed <= 0 ? 0 : ease(timing.easing, (float) (elapsed / timing.durationMs));
                    curAlpha = lerp(startAlpha, end == null ? 1 : end.toAlpha, p);
                    curX = lerp(startX, end == null ? 0 : end.toX, p);
                    curY = lerp(startY, end == null ? 0 : end.toY, p);
                    curScaleX = lerp(startScaleX, end == null ? 1 : end.toScaleX, p);
                    curScaleY = lerp(startScaleY, end == null ? 1 : end.toScaleY, p);
                }
            }
        }
    }

    private static final class HoverMeter {
        final double durationMs;
        boolean hovered;
        double changedAtMs = -100000.0;
        float from, shown;

        HoverMeter(double durationMs) {
            this.durationMs = durationMs;
        }

        void update(double nowMs, boolean isHovered) {
            if (isHovered != hovered) {
                hovered = isHovered;
                from = shown;
                changedAtMs = nowMs;
            }
            float target = hovered ? 1.0F : 0.0F;
            double elapsed = nowMs - changedAtMs;
            if (elapsed >= durationMs) {
                shown = target;
            } else if (elapsed > 0.0) {
                float p = ease("out-cubic", (float) (elapsed / durationMs));
                shown = from + (target - from) * p;
            }
        }
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    private static float clamp01(float v) { return Math.max(0.0F, Math.min(1.0F, v)); }
    private static @NonNull String str(@Nullable Object o, @NonNull String def) { return o == null ? def : String.valueOf(o).trim(); }
    private static double dbl(@Nullable Object o, double def) {
        if (o == null) return def;
        try {
            double value = o instanceof Number n ? n.doubleValue() : Double.parseDouble(String.valueOf(o).trim());
            return Float.isFinite((float) value) ? value : def;
        }
        catch (NumberFormatException ignored) { return def; }
    }
    private static boolean bool(@Nullable Object o, boolean def) {
        if (o instanceof Boolean b) return b;
        return o == null ? def : Boolean.parseBoolean(String.valueOf(o).trim());
    }
}
