package pers.neige.engine.client.effect.particle;

import com.google.gson.JsonParser;
import lombok.val;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParticleCollisionTest {
    @Test void contactChangesOnlyBlockedAxesAndSlowsMotion() {
        val collision = new ParticleCollision(0.05, 0.5, 20, false);
        val result = collision.rebound(3, -8, 0, false, true, false);
        assertEquals(2.4, result.x, 1e-6);
        assertEquals(3.2, result.y, 1e-6);
        assertEquals(new Vector3d(), new ParticleCollision(0.05, 0, 0, false)
            .rebound(0, -8, 0, false, true, false));
        assertNull(new ParticleCollision(0.05, 1, 0, true).rebound(3, -8, 0, false, true, false));
    }

    @Test void optionalAndBounded() {
        assertNull(ParticleCollision.read(null));
        assertNull(ParticleCollision.read(JsonParser.parseString("{\"enabled\":0}").getAsJsonObject()));
        assertThrows(IllegalArgumentException.class, () -> new ParticleCollision(0.51, 1, 0, false));
        assertThrows(IllegalArgumentException.class, () -> new ParticleCollision(0.2, -1, 0, false));
        val collision = ParticleCollision.read(JsonParser.parseString("{\"enabled\":true,\"expire_on_contact\":true}")
            .getAsJsonObject());
        assertTrue(collision.expire());
    }
}
