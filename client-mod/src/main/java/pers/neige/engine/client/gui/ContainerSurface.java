package pers.neige.engine.client.gui;

import pers.neige.engine.client.internal.Registration;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.jetbrains.annotations.Nullable;

/**
 * Optional client-side presentation for an existing menu. The original screen
 * owns its slots, transactions, prediction and lifecycle. A factory returns
 * null to leave an unknown screen entirely under vanilla control.
 */
public interface ContainerSurface extends GuiSurface {
    static AutoCloseable register(Function<AbstractContainerScreen<?>, ContainerSurface> factory) {
        Objects.requireNonNull(factory);
        if (!ContainerFactories.ALL.addIfAbsent(factory)) throw new IllegalArgumentException("duplicate factory");
        return new Registration(() -> ContainerFactories.ALL.remove(factory));
    }
    static @Nullable ContainerSurface open(AbstractContainerScreen<?> host) {
        for (var factory : ContainerFactories.ALL) {
            var view = factory.apply(host);
            if (view != null) return view;
        }
        return null;
    }
    /** Result is always a menu slot index. -1 means the pointer is outside the slots. */
    int slotAt(double x, double y);
    /** Separate explicit click targets (e.g. a confirm button mapped to a server slot). Uses native InputConstants button IDs. */
    default int actionAt(double x, double y, int button) { return -1; }
    default Map<String, String> state() { return Map.of(); }
}

final class ContainerFactories {
    static final CopyOnWriteArrayList<Function<AbstractContainerScreen<?>, ContainerSurface>> ALL = new CopyOnWriteArrayList<>();
    private ContainerFactories() { }
}
