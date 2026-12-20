package pers.neige.engine.user;

import java.util.UUID;
import lombok.Getter;
import lombok.NonNull;
import org.bukkit.entity.Player;
import pers.neige.engine.data.GuiDefinition;

@Getter
public final class GuiSession extends GuiInstance {
    public GuiSession(@NonNull Player player, @NonNull GuiDefinition definition) {
        super(UUID.randomUUID().toString(), "screen", player, definition);
    }
}
