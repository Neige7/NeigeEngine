package pers.neige.engine.client.effect.world;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;

class WeaponAnimationsTest {
    private static @NonNull NbtCompound rule(@NonNull String hand, @NonNull String attack) {
        return new NbtCompound().putString("model", "guardian").putString("hand", hand)
            .putString("attack", attack).putCompound("item-condition", new NbtCompound().putString("name", "Sword"));
    }

    @Test
    void selectsEachBoneIndependentlyAndOnlyChecksEligibleCandidates() {
        val catalog = new WeaponAnimations();
        catalog.load(new NbtCompound()
            .putCompound("invalid", rule("any", "wrong").putString("rule", "this &&"))
            .putCompound("other-hand", rule("off", "wrong"))
            .putCompound("rare", rule("main", "rare-slash"))
            .putCompound("ordinary", rule("any", "slash"))
            .putCompound("later", rule("main", "ignored"))
            .putCompound("ring-attack", rule("any", "spin").putString("bone", "ring")));
        val checks = new AtomicInteger();
        val result = catalog.select("guardian", true, "main", bone -> true,
            item -> checks.incrementAndGet() != 1, clip -> true);
        assertEquals(3, checks.get());
        assertEquals("slash", result.clip(""));
        assertEquals("spin", result.clip("ring"));
        val data = new JsonObject();
        result.describe(data);
        assertEquals("ordinary", data.get("weapon-rule").getAsString());
        assertEquals("ring-attack", data.getAsJsonObject("weapon-layers").get("ring").getAsString());
        assertEquals("main", data.get("weapon-hand").getAsString());
        assertEquals("attack", data.get("weapon-action").getAsString());

        val manual = catalog.select("guardian", true, "main", String::isEmpty, item -> true, clip -> true);
        assertEquals("rare-slash", manual.clip(""));
        assertNull(manual.clip("ring"));
        val layerOnly = catalog.select("guardian", true, "off", bone -> !bone.isEmpty(), item -> true, clip -> true);
        layerOnly.describe(data);
        assertEquals("", data.get("weapon-rule").getAsString());
        assertEquals("off", data.get("weapon-hand").getAsString());
        assertEquals("spin", layerOnly.clip("ring"));
    }

    @Test
    void missingClipsFallThroughAndReloadDropsThePreviousCatalog() {
        val catalog = new WeaponAnimations();
        catalog.load(new NbtCompound()
            .putCompound("missing", rule("any", "slash").putString("use", "unavailable"))
            .putCompound("guard", rule("off", "pulse").putString("use", "block")));
        val active = catalog.select("guardian", false, "off", bone -> true, item -> true, "block"::equals);
        assertEquals("block", active.clip(""));
        val data = new JsonObject();
        active.describe(data);
        assertEquals("use", data.get("weapon-action").getAsString());
        assertSame(WeaponAnimations.Selection.EMPTY, catalog.select("guardian", false, "main",
            bone -> true, item -> true, "block"::equals));
        assertSame(WeaponAnimations.Selection.EMPTY, catalog.select("guardian", true, "off",
            bone -> true, item -> false, clip -> true));
        catalog.load(null);
        assertFalse(catalog.has("guardian"));
        val empty = catalog.select("guardian", true, "off", bone -> true, item -> true, clip -> true);
        empty.describe(data);
        assertEquals("", data.get("weapon-hand").getAsString());
        assertEquals("", data.get("weapon-action").getAsString());
        assertEquals(0, data.getAsJsonObject("weapon-layers").size());
    }
}
