package pers.neige.engine.client.effect.screen;

import com.google.gson.JsonObject;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.common.MinecraftForge;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.network.EnvironmentPreset;
import pers.neige.engine.common.network.EnvironmentPreset.Weather;

/** Visual overrides are active only while rendering the current client level. */
public final class ClientEnvironment {
    private record Active(@NonNull ClientLevel level, @NonNull String id, @NonNull EnvironmentPreset preset,
                          int time, @NonNull Weather weather) {}
    private @Nullable Active active;
    private int remaining;
    private long fogSequence;
    private int originalColor, color;
    private @NonNull Metrics metrics = new Metrics();
    private boolean rendering;

    public void register() {
        val bus = MinecraftForge.EVENT_BUS;
        bus.addListener(this::fog);
        bus.addListener(this::color);
        bus.addListener(this::rendered);
    }

    public void rendering(boolean value) {
        rendering = value;
        if (value) {
            metrics.rain = metrics.snow = 0;
            metrics.cloud = 0;
        }
    }

    public int time(@NonNull ClientLevel level) {
        return rendering && active != null && active.level == level ? active.time : -1;
    }

    public float light(@NonNull ClientLevel level, float partial) {
        if (time(level) < 0) return level.getSkyDarken(partial);
        // Sample the configured day independently from visual precipitation. Vanilla's
        // light texture combines this intensity with the dimension's block-light curve.
        float daylight = net.minecraft.util.Mth.clamp(
            net.minecraft.util.Mth.cos(level.getSunAngle(partial)) * 2f + .2f, 0, 1);
        metrics.light = daylight * .8f + .2f;
        return metrics.light;
    }

    public boolean renderClouds() {
        if (rendering && active != null && active.preset.hideClouds()) return false;
        metrics.cloud = -1;
        return true;
    }

    public Biome.@NonNull Precipitation column(Biome.@NonNull Precipitation original) {
        val result = switch (currentWeather()) {
            case CLEAR -> Biome.Precipitation.NONE;
            case SNOW -> Biome.Precipitation.SNOW;
            case RAIN -> Biome.Precipitation.RAIN;
            case INHERIT -> original;
        };
        if (result == Biome.Precipitation.SNOW) metrics.snow++;
        if (result == Biome.Precipitation.RAIN) metrics.rain++;
        return result;
    }

    public @NonNull Weather currentWeather() {
        return rendering && active != null && active.level == Minecraft.getInstance().level ? active.weather : Weather.INHERIT;
    }

    private static boolean overworld(@NonNull ClientLevel level) {
        return level.effects().skyType() == DimensionSpecialEffects.SkyType.NORMAL;
    }

    public boolean play(@NonNull String id, @NonNull EnvironmentPreset preset) {
        val level = Minecraft.getInstance().level;
        if (level == null) return false;
        val weather = overworld(level) ? preset.weather() : Weather.INHERIT;
        val next = new Active(level, id, preset, overworld(level) ? preset.time() : -1, weather);
        stop("*");
        active = next;
        remaining = preset.duration();
        if (!preset.skybox().isEmpty()) {
            if (overworld(level)) metrics.sky.load(preset.skybox());
            else metrics.sky.fallback = "unsupported-dimension";
        }
        return true;
    }

    public void stop(@NonNull String id) {
        if (!id.equals("*") && (active == null || !id.equals(active.id))) return;
        metrics.sky.close();
        active = null;
        remaining = 0;
        metrics = new Metrics();
    }

    public void tick() {
        if (active != null && (--remaining == 0 || active.level != Minecraft.getInstance().level)) stop("*");
    }

    public void refresh() {
        if (active == null || active.preset.skybox().isEmpty()
            || !overworld(active.level)) return;
        metrics.sky.refreshes++;
        metrics.sky.load(active.preset.skybox());
    }

    public @NonNull Weather weather(@NonNull ClientLevel level) {
        return rendering && active != null && active.level == level ? active.weather : Weather.INHERIT;
    }


    private void color(ViewportEvent.@NonNull ComputeFogColor event) {
        originalColor = color = Math.round(255 * event.getRed()) << 16 | Math.round(255 * event.getGreen()) << 8
            | Math.round(255 * event.getBlue());
        if (event.getCamera().getFluidInCamera() != FogType.NONE || active == null || active.preset.fogColor() < 0) return;
        color = active.preset.fogColor();
        event.setRed((color >> 16 & 255) / 255f);
        event.setGreen((color >> 8 & 255) / 255f);
        event.setBlue((color & 255) / 255f);
    }

    private void fog(ViewportEvent.@NonNull RenderFog event) {
        if (event.getType() != FogType.NONE) return;
        metrics.fog.capture(event, ++fogSequence, event.getNearPlaneDistance(), event.getFarPlaneDistance(), originalColor);
        if (active != null && active.preset.fogEnd() > 0) {
            float far = Math.min(event.getFarPlaneDistance(), active.preset.fogEnd());
            event.setFarPlaneDistance(far);
            event.setNearPlaneDistance(Math.min(active.preset.fogStart(), Math.nextDown(far)));
            event.setCanceled(true);
        }
        metrics.fog.draw(event, fogSequence, event.getNearPlaneDistance(), event.getFarPlaneDistance(), color);
    }

    private static final class Metrics {
        final @NonNull ClientSkybox sky = new ClientSkybox();
        final @NonNull FogFrame fog = new FogFrame();
        volatile int frames, rain, snow, cloud;
        volatile float sun, light = -1, intensity;
    }

    private void rendered(@NonNull RenderLevelStageEvent event) {
        val level = Minecraft.getInstance().level;
        if (level == null || !rendering) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) metrics.sky.draw(event);
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        metrics.intensity = level.getRainLevel(event.getPartialTick());
        metrics.sun = level.getSunAngle(event.getPartialTick());
        metrics.frames++;
    }

    public @NonNull JsonObject state() {
        val result = new JsonObject();
        result.addProperty("id", active == null ? "" : active.id);
        result.addProperty("remaining", remaining);
        result.addProperty("time", active == null || active.time < 0 ? -1 : active.preset.time());
        result.addProperty("weather", active == null ? "INHERIT" : active.weather.name());
        result.addProperty("frames", metrics.frames);
        result.addProperty("rain", metrics.rain);
        result.addProperty("snow", metrics.snow);
        result.addProperty("intensity", metrics.intensity);
        result.addProperty("cloud-color", metrics.cloud);
        result.addProperty("sun-angle", metrics.sun);
        result.addProperty("sky-light", metrics.light);
        result.addProperty("sky-size", metrics.sky.size);
        result.addProperty("sky-frames", metrics.sky.frames);
        result.addProperty("sky-refreshes", metrics.sky.refreshes);
        result.addProperty("sky-fallback", metrics.sky.fallback);
        metrics.fog.write(result);
        return result;
    }
}
