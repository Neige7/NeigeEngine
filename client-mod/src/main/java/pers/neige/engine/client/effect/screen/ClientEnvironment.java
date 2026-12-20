package pers.neige.engine.client.effect.screen;

import com.google.gson.JsonObject;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.clock.ClockInstance;
import net.minecraft.util.ARGB;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.timeline.Timelines;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.network.EnvironmentPreset;
import pers.neige.engine.common.network.EnvironmentPreset.Weather;

/** Replaces visual samples for this viewer. The level's clocks and weather keep updating normally. */
public final class ClientEnvironment {
    private static final @NonNull ContextKey<Metrics> FRAME =
        new ContextKey<>(Identifier.fromNamespaceAndPath("neigeengine", "environment"));
    private record FixedClock(long totalTicks) implements ClockInstance {
        public float partialTick() { return 0; }
        public float rate() { return 0; }
        public boolean isPaused() { return true; }
    }

    private record Day(float sun, float moon, float stars, float brightness, @NonNull org.joml.Vector4fc sunrise,
                       @NonNull org.joml.Vector3fc sky, int clouds, int fog, float light, @NonNull org.joml.Vector3fc tint) {
        static @Nullable Day sample(@NonNull ClientLevel level, int time) {
            val player = Minecraft.getInstance().player;
            if (time < 0 || player == null || level.dimensionType().skybox() != DimensionType.Skybox.OVERWORLD) return null;
            val day = level.registryAccess().lookupOrThrow(Registries.TIMELINE).get(Timelines.OVERWORLD_DAY);
            if (day.isEmpty()) return null;
            val clock = new FixedClock(time);
            val attrs = EnvironmentAttributeSystem.builder()
                .addConstantLayer(level.dimensionType().attributes())
                .addConstantLayer(level.getBiome(player.blockPosition()).value().getAttributes())
                .addTimelineLayer(day.get(), ignored -> clock).build();
            val pos = player.position();
            return new Day((float) Math.toRadians(attrs.getValue(EnvironmentAttributes.SUN_ANGLE, pos)),
                (float) Math.toRadians(attrs.getValue(EnvironmentAttributes.MOON_ANGLE, pos)),
                (float) Math.toRadians(attrs.getValue(EnvironmentAttributes.STAR_ANGLE, pos)),
                attrs.getValue(EnvironmentAttributes.STAR_BRIGHTNESS, pos),
                attrs.getValue(EnvironmentAttributes.SUNRISE_SUNSET_COLOR, pos),
                attrs.getValue(EnvironmentAttributes.SKY_COLOR, pos),
                ARGB.colorFromVector4f(attrs.getValue(EnvironmentAttributes.CLOUD_COLOR, pos)),
                ARGB.colorFromVector3f(attrs.getValue(EnvironmentAttributes.FOG_COLOR, pos)) & 0xffffff,
                attrs.getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, pos),
                attrs.getValue(EnvironmentAttributes.SKY_LIGHT_COLOR, pos));
        }
    }

    private record Active(@NonNull ClientLevel level, @NonNull String id, @NonNull EnvironmentPreset preset,
                          @Nullable Day day, @NonNull Weather weather) {}
    private @Nullable Active active;
    private int remaining;
    private long fogSequence;
    private @NonNull Metrics metrics = new Metrics();

    public boolean play(@NonNull String id, @NonNull EnvironmentPreset preset) {
        val level = Minecraft.getInstance().level;
        if (level == null) return false;
        val weather = level.dimensionType().skybox() == DimensionType.Skybox.OVERWORLD ? preset.weather() : Weather.INHERIT;
        val next = new Active(level, id, preset, Day.sample(level, preset.time()), weather);
        stop("*");
        active = next;
        remaining = preset.duration();
        if (!preset.skybox().isEmpty()) {
            if (level.dimensionType().skybox() == DimensionType.Skybox.OVERWORLD) metrics.sky.load(preset.skybox());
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
            || active.level.dimensionType().skybox() != DimensionType.Skybox.OVERWORLD) return;
        metrics.sky.refreshes++;
        metrics.sky.load(active.preset.skybox());
    }

    public @NonNull Weather weather(@NonNull ClientLevel level) {
        return active != null && active.level == level ? active.weather : Weather.INHERIT;
    }

    public void light(@NonNull LightmapRenderState state) {
        if (active == null || active.day == null || active.level != Minecraft.getInstance().level) return;
        state.skyFactor = active.day.light;
        state.skyLightColor = active.day.tint;
        metrics.light = state.skyFactor;
    }

    private static int rgb(@NonNull FogData fog) {
        return Math.round(255 * fog.color.x) << 16 | Math.round(255 * fog.color.y) << 8 | Math.round(255 * fog.color.z);
    }

    public void fog(@NonNull ViewportEvent.RenderFog event) {
        fogSequence++;
        if (!(event.getEnvironment() instanceof AtmosphericFogEnvironment)) return;
        val fog = event.getFogData();
        metrics.fog.capture(fog, fogSequence, fog.environmentalStart, fog.environmentalEnd, rgb(fog));
        if (active == null || active.level != Minecraft.getInstance().level) return;
        val preset = active.preset;
        int color = preset.fogColor();
        if (color < 0 && active.day != null) color = active.day.fog;
        if (color >= 0) fog.color.set(ARGB.red(color) / 255f, ARGB.green(color) / 255f, ARGB.blue(color) / 255f, fog.color.w);
        if (preset.fogEnd() > 0) {
            fog.environmentalEnd = Math.min(fog.environmentalEnd, preset.fogEnd());
            fog.environmentalStart = Math.min(preset.fogStart(), Math.nextDown(fog.environmentalEnd));
            fog.skyEnd = Math.min(fog.skyEnd, preset.fogEnd());
            fog.cloudEnd = Math.min(fog.cloudEnd, preset.fogEnd());
        }
    }

    public void extract(@NonNull ExtractLevelRenderStateEvent event) {
        val state = event.getRenderState();
        state.setRenderData(FRAME, metrics);
        if (active == null || active.level != event.getLevel()) return;
        val sky = state.skyRenderState;
        val day = active.day;
        if (day != null && sky.skybox == DimensionType.Skybox.OVERWORLD) {
            sky.sunAngle = day.sun;
            sky.moonAngle = day.moon;
            sky.starAngle = day.stars;
            sky.starBrightness = day.brightness;
            sky.sunriseAndSunsetColor = day.sunrise;
            sky.skyColor = day.sky;
            if (state.cloudColor != 0) state.cloudColor = day.clouds;
        }
        if (active.weather != Weather.INHERIT) sky.rainBrightness = 1 - state.weatherRenderState.intensity;
        if (active.preset.hideClouds()) state.cloudColor = 0;
    }

    // The render thread only updates the metrics captured with this frame, never a later session.
    private static final class Metrics {
        final @NonNull ClientSkybox sky = new ClientSkybox();
        final @NonNull FogFrame fog = new FogFrame();
        volatile int frames, rain, snow, cloud;
        volatile float sun, light = -1, intensity;
    }

    public void renderSky(@NonNull RenderLevelStageEvent.AfterSky event) {
        val state = event.getLevelRenderState();
        val frame = state.getRenderData(FRAME);
        if (frame != null && state.skyRenderState.skybox == DimensionType.Skybox.OVERWORLD) {
            frame.sky.draw(state.cameraRenderState);
        }
    }

    public void rendered(@NonNull RenderLevelStageEvent.AfterWeather event) {
        val state = event.getLevelRenderState();
        val frame = state.getRenderData(FRAME);
        if (frame == null) return;
        val weather = state.weatherRenderState;
        val fog = state.cameraRenderState.fogData;
        frame.rain = weather.rainColumns.size();
        frame.snow = weather.snowColumns.size();
        frame.intensity = weather.intensity;
        frame.cloud = state.cloudColor;
        frame.sun = state.skyRenderState.sunAngle;
        frame.fog.draw(fog, fogSequence, fog.environmentalStart, fog.environmentalEnd, rgb(fog));
        frame.frames++;
    }

    public @NonNull JsonObject state() {
        val result = new JsonObject();
        result.addProperty("id", active == null ? "" : active.id);
        result.addProperty("remaining", remaining);
        result.addProperty("time", active == null || active.day == null ? -1 : active.preset.time());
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
