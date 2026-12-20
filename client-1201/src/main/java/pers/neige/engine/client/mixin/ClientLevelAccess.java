package pers.neige.engine.client.mixin;

import lombok.NonNull;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.LevelEntityGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ClientLevel.class)
public interface ClientLevelAccess {
    @Invoker(value = "m_142646_", remap = false)
    @NonNull LevelEntityGetter<Entity> neigeengine$entities();
}
