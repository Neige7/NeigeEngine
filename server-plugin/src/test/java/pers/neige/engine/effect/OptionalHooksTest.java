package pers.neige.engine.effect;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import pers.neige.engine.effect.IntegrationManager.Request;

class OptionalHooksTest {
    @Test
    void limitsServerActionsToNamedProvidersAndExactOperations() {
        val skill = Request.parse("mythicmobs FlameStrike", false);
        assertEquals("FlameStrike", skill.id());
        assertEquals("neigeengine.skill.mythicmobs.flamestrike", skill.permission());
        val npc = Request.parse("citizens 42 set guardian", true);
        assertEquals("neigeengine.npc.citizens.42", npc.permission());
        assertEquals("set guardian", npc.model());
        assertEquals("restore", Request.parse("example guide restore", true).model());
        for (val invalid : List.of("mythicmobs", "mythicmobs *", "a.b abc", "provider name extra",
            "mythicmobs abc;test", "provider a.b", "provider " + "x".repeat(65))) {
            assertNull(Request.parse(invalid, false));
        }
        for (val invalid : List.of("npc id", "npc id set", "npc id set a b", "npc id restore b", "npc id hide")) {
            assertNull(Request.parse(invalid, true));
        }
    }

    @Test
    void optionalApisValidateSignaturesAndPropagateSkillResults() throws ReflectiveOperationException {
        val adapter = OptionalHooks.mythic(new Skills());
        assertTrue(adapter.test(null, "success"));
        assertFalse(adapter.test(null, "cooldown"));
        assertThrows(IllegalStateException.class, () -> adapter.test(null, "error"));
        assertThrows(NoSuchMethodException.class, () -> OptionalHooks.mythic(new Object()));
        assertThrows(NoSuchMethodException.class, () -> OptionalHooks.citizens(new Skills()));
    }

    @Test
    void resolvesOnlySpawnedAndCanonicalNpcIds() throws ReflectiveOperationException {
        val plugin = new Citizens();
        val resolve = OptionalHooks.citizens(plugin);
        for (val invalid : List.of("-1", "01", "x", "2147483648")) assertNull(resolve.apply(null, invalid));
        assertEquals(0, plugin.lookups);
        assertNull(resolve.apply(null, "42"));
        assertEquals(1, plugin.lookups);
        assertEquals(0, plugin.reads);
        plugin.spawned = true;
        assertNull(resolve.apply(null, "42"));
        assertEquals(1, plugin.reads);
    }

    public static final class Citizens {
        int lookups;
        int reads;
        boolean spawned;
        public @NonNull Citizens getNPCRegistry() { return this; }
        public @NonNull Citizens getById(int id) { lookups++; return this; }
        public boolean isSpawned() { return spawned; }
        public @Nullable Entity getEntity() { reads++; return null; }
    }

    @Test
    void onlyQueriesMythicRegistryForFullUuids() throws ReflectiveOperationException {
        val plugin = new Skills();
        val resolver = OptionalHooks.mythicNpc(plugin);
        for (val invalid : List.of("1-2-3-4-5", "42", "npc", "NotAUuid")) assertNull(resolver.apply(null, invalid));
        assertEquals(0, plugin.lookups);
        val id = UUID.randomUUID().toString();
        assertNull(resolver.apply(null, id));
        assertEquals(1, plugin.lookups);
        assertEquals("neigeengine.npc.mythicmobs." + id, Request.parse("mythicmobs " + id + " set guardian", true).permission());
        assertThrows(NoSuchMethodException.class, () -> OptionalHooks.mythicNpc(new Citizens()));
    }

    public static final class Skills {
        int lookups;
        public boolean isMythicMob(@NonNull UUID id) { lookups++; return false; }
        public @NonNull Skills getAPIHelper() { return this; }
        public boolean castSkill(@Nullable Entity caster, @NonNull String id) {
            if (id.equals("error")) throw new IllegalStateException();
            return id.equals("success");
        }
    }
}
