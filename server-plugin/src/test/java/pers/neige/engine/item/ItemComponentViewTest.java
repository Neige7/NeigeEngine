package pers.neige.engine.item;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.NonNull;
import lombok.val;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ItemComponentViewTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        val out = System.out;
        val err = System.err;
        try {
            Bootstrap.bootStrap();
        } finally {
            System.setOut(out);
            System.setErr(err);
        }
    }

    private final @NonNull Map<DataComponentType<?>, Integer> reads = new HashMap<>();

    private @NonNull ItemStack stack(@NonNull DataComponentMap prototype) {
        return new ItemStack(Holder.direct(Items.DIAMOND, prototype.filter(type -> {
            reads.merge(type, 1, Integer::sum);
            return true;
        })));
    }

    @Test
    void remembersMissingTextOnlyForOneLookup() {
        val stack = stack(DataComponentMap.EMPTY);
        val view = new ItemComponentView(stack, () -> RegistryAccess.EMPTY);
        assertNull(view.name(false));
        assertTrue(view.lore(false).isEmpty());
        assertNull(view.name(true));
        assertTrue(view.lore(true).isEmpty());
        assertFalse(view.exists("minecraft:custom_name"));
        assertFalse(view.exists("minecraft:lore"));
        assertEquals(Map.of(DataComponents.CUSTOM_NAME, 1, DataComponents.LORE, 1), reads);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Gem"));
        stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Rare"))));
        val next = new ItemComponentView(stack, () -> RegistryAccess.EMPTY);
        assertEquals("Gem", next.name(true));
        assertSame(next.name(true), next.name(true));
        assertEquals(List.of("Rare"), next.lore(false));
        assertSame(next.lore(false), next.lore(false));
    }

    @Test
    void sharesConvertedValuesAcrossCandidatesAndSeparatesNbtFromComponentIds() {
        val data = new CompoundTag();
        data.putLong("tier", 9007199254740993L);
        data.putInt("minecraft:max_stack_size", 1024);
        val stack = stack(DataComponentMap.builder().set(DataComponents.CUSTOM_DATA, CustomData.of(data))
            .set(DataComponents.MAX_STACK_SIZE, 64).build());
        val encodes = new AtomicInteger();
        val view = new ItemComponentView(stack, () -> {
            encodes.incrementAndGet();
            return RegistryAccess.EMPTY;
        });
        val path = "minecraft:custom_data`tier";
        assertEquals("9007199254740993", view.component(path));
        assertSame(view.component(path), view.component(path));
        assertSame(view.nbt("tier"), view.nbt("tier"));
        assertEquals("1024", view.nbt("minecraft:max_stack_size"));
        assertTrue(view.exists("minecraft:max_stack_size"));
        assertEquals(0, encodes.get());
        assertEquals("64", view.component("minecraft:max_stack_size"));
        assertSame(view.component("minecraft:max_stack_size"), view.component("minecraft:max_stack_size"));
        assertEquals(1, encodes.get());
        assertEquals(Map.of(DataComponents.CUSTOM_DATA, 1, DataComponents.MAX_STACK_SIZE, 1), reads);
    }

    @Test
    void sharesOneEncodingAcrossNestedModelDataChecks() {
        val model = new CustomModelData(List.of(7.5f), List.of(), List.of("rare"), List.of());
        val stack = stack(DataComponentMap.builder().set(DataComponents.CUSTOM_MODEL_DATA, model).build());
        val encodes = new AtomicInteger();
        val view = new ItemComponentView(stack, () -> {
            encodes.incrementAndGet();
            return RegistryAccess.EMPTY;
        });
        val key = "minecraft:custom_model_data";
        assertTrue(view.exists(key));
        assertEquals(0, encodes.get());
        val value = view.component(key + "`floats`0");
        assertEquals("7.5", value);
        assertEquals("rare", view.component(key + "`strings`0"));
        assertFalse(view.exists(key + "`floats`1"));
        assertTrue(view.exists(key + "`floats`0"));
        assertSame(value, view.component(key + "`floats`0"));
        assertEquals(Map.of(DataComponents.CUSTOM_MODEL_DATA, 1), reads);
        assertEquals(1, encodes.get());
    }

    @Test
    void preservesMissingAndUnknownPresenceResultsForOneLookup() {
        val stack = stack(DataComponentMap.EMPTY);
        val view = new ItemComponentView(stack, () -> RegistryAccess.EMPTY);
        val path = "minecraft:custom_data`tier";
        assertFalse(view.exists(path));
        assertNull(view.component(path));
        assertNull(view.exists("missing:component"));
        assertFalse(view.exists(path));
        assertNull(view.component(path));
        assertNull(view.exists("missing:component"));
        assertEquals(Map.of(DataComponents.CUSTOM_DATA, 1), reads);
        val data = new CompoundTag();
        data.putInt("tier", 7);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        val next = new ItemComponentView(stack, () -> RegistryAccess.EMPTY);
        assertTrue(next.exists(path));
        assertEquals("7", next.component(path));
    }
}
