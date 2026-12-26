package pers.neige.engine.client.effect.world;

import java.util.UUID;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SceneBindingTest {
    @Test void aSwapDiscardsOnlyAnUncommittedScene() {
        assertFalse(SceneBinding.interrupted("strike","idle",0,4,false));
        assertFalse(SceneBinding.interrupted("strike","strike",1,4,false));
        assertTrue(SceneBinding.interrupted("strike","",1,4,false));
        assertTrue(SceneBinding.interrupted("strike","idle",2,4,true));
        assertTrue(SceneBinding.interrupted("strike","dodge",3,4,true));
        assertFalse(SceneBinding.interrupted("strike","idle",4,4,true));
        assertFalse(SceneBinding.interrupted("","idle",1,4,false));
    }
    @Test void replacementIsLocalToThePresetAndTarget() {
        var one = new UUID(0, 1);
        var two = new UUID(0, 2);
        var key = SceneBinding.key("cast", one, true);
        assertEquals(key, SceneBinding.key("cast", one, true));
        assertNotEquals(key, SceneBinding.key("cast", two, true));
        assertNotEquals(key, SceneBinding.key("impact", one, true));
        assertNotEquals(key, one);
        assertEquals("cast", SceneBinding.key("cast", one, false));
        assertThrows(IllegalArgumentException.class, () -> SceneBinding.key("cast", null, true));
    }
    @Test void hideOnlyTheCameraOwnerInFirstPerson() {
        for (int i = 0; i < 8; i++) assertEquals(i == 6, SceneBinding.hidden((i&1)>0, (i&2)>0, (i&4)>0));
    }
    @Test void rootRotationMovesLocatorAndBasisExactlyOnce() {
        var local = new Matrix4f().translation(1, 2, -3).rotateX(0.125f);
        float yaw = (float)(Math.PI / 2);
        var result = SceneBinding.orient(local, yaw);
        assertTrue(new Matrix4f().rotationY(yaw).mul(local).equals(result, 0.000001f));
        assertEquals(-3, result.m30(), 0.000001f);
        assertEquals(-1, result.m32(), 0.000001f);
        assertEquals(1, local.m30());
        assertNull(SceneBinding.orient(null, yaw));
        assertSame(local, SceneBinding.orient(local, 0));
    }

    @Test void placedAndPerTargetKeysHaveSeparateLifetimes() {
        var uuid = UUID.randomUUID();
        var placed = new SceneBinding("effect", uuid, true);
        var bound = new SceneBinding("effect", uuid);
        assertNotEquals(placed, bound);
        assertNotEquals(placed.stateKey(), bound.stateKey());
        assertEquals(placed, new SceneBinding("effect", uuid, true));
    }
}
