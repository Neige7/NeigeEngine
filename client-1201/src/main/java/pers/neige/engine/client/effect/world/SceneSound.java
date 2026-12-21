package pers.neige.engine.client.effect.world;

import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import pers.neige.engine.client.platform.ResourceLocations;
import pers.neige.engine.common.nbt.NbtCompound;

final class SceneSound extends AbstractTickableSoundInstance {
    // Sounds started and still owned by a scene, including locator children.
    static int managed;
    private boolean started;
    int starts;
    int updates;

    SceneSound(@NonNull NbtCompound config) {
        super(SoundEvent.createVariableRangeEvent(ResourceLocations.parse(config.getString("sound", ""))),
            SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
        volume = (float) pers.neige.engine.client.platform.Numbers.clamp(config.getDouble("volume", 1), 0, 4);
        pitch = (float) pers.neige.engine.client.platform.Numbers.clamp(config.getDouble("pitch", 1), 0.5, 2);
        looping = config.getBoolean("loop", false);
    }

    // Positions are updated by the owner on the client thread. A missing target is silent.
    void follow(@NonNull Vec3 position) {
        x = position.x;
        y = position.y;
        z = position.z;
        if (started || isStopped()) return;
        started = true;
        val manager = Minecraft.getInstance().getSoundManager();
        if (manager.getSoundEvent(getLocation()) == null) throw new IllegalArgumentException("Missing sound event");
        manager.play(this);
        if (manager.isActive(this)) {
            starts++;
            managed++;
        }
    }

    @Override public void tick() { updates++; }

    void close() {
        if (isStopped()) return;
        if (started) Minecraft.getInstance().getSoundManager().stop(this);
        if (starts > 0) managed--;
        stop();
    }
}
