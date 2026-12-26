package pers.neige.engine.client.effect.world;

import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Set;
import java.util.HashSet;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerRigTest {
    @Test void placementMovesAuthoredGripToThePalm() {
        var data = JsonParser.parseString("""
            {"version":1,"anchors":{"palm":{"locator":"RightHandLocator"}},
             "right":{"anchor":"palm","items":{"minecraft:diamond_sword":
               {"hold":{"grip":[0,-6,0],"rotation":[0,0,0],"scale":1}}}}}
            """).getAsJsonObject();
        var installed = new HashSet<String>();
        var rig = PlayerRig.read(data, a -> { installed.add(a.id()); return true; },
            installed::contains, ignored -> fail("unexpected warning"));
        assertEquals(Set.of("palm"), installed);
        assertEquals("palm", rig.right().anchor());
        var matrix = new Matrix4f().translation(4, 20, -2);
        var placement = rig.right().select("minecraft:diamond_sword", false);
        assertNotNull(placement);
        placement.apply(matrix, null, 1);
        assertEquals(new Vector3f(4, 26, -2), matrix.getTranslation(new Vector3f()));
    }


    @Test void actualItemCoordinatesMeetBothRotatedPalmsAtDifferentScales() {
        var grip = new Vector3f(1, -3, 2);
        var span = new Vector3f(4, -4, 2);
        var placement = new PlayerRig.Placement(grip, new Quaternionf().rotationY(.45f), 1.25f, span, 15);
        for (float size : new float[]{.7f, 1f}) {
            var root = new Matrix4f().translation(1, 2, 3).rotateZYX(.2f, -.4f, .5f).scale(size / 16);
            var palm = new Matrix4f(root).translate(5, 13, 0).rotateX(.8f);
            var other = new Matrix4f(root).translate(-3, 15, 4);
            var original = new Matrix4f(other);
            var center = palm.getTranslation(new Vector3f());
            var result = placement.apply(palm, other, 20);
            assertNotNull(result);
            result.scale(16);
            assertTrue(result.transformPosition(new Vector3f(grip).div(16)).distance(center) < 1e-5f);
            var contact = result.transformPosition(new Vector3f(grip).add(span).div(16));
            assertTrue(contact.distance(other.getTranslation(new Vector3f())) < 1e-5f);
            assertEquals(original, other);
        }
        assertEquals(new Vector3f(4, -4, 2), span);
        assertEquals(new Vector3f(1, -3, 2), grip);
    }

    @Test void supportPreservesWidthAndBoundsExtensionEvenAtReversal() {
        var placement = new PlayerRig.Placement(new Vector3f(), new Quaternionf(), 1, new Vector3f(0, 8, 0), 10);
        for (float y : new float[]{-8, .1f, 90, 0}) {
            var result = placement.apply(new Matrix4f(), new Matrix4f().translation(0, y, 0), 10);
            assertNotNull(result);
            assertEquals(y < 0 ? -8 : y == 0 ? 8 : y < 1 ? 4 : 16,
                result.transformPosition(new Vector3f(0, 8, 0)).y, .0001f);
            assertEquals(1, result.transformDirection(new Vector3f(1, 0, 0)).length(), .0001f);
        }
        assertEquals(new Matrix4f(), placement.apply(new Matrix4f(), null, 10));
        assertEquals(new Matrix4f(), placement.apply(new Matrix4f(), new Matrix4f().translation(9, 0, 0), 0));
        assertNull(placement.apply(new Matrix4f().scale(0), null, 10));
        var halfway = placement.apply(new Matrix4f(), new Matrix4f().translation(8, 0, 0), 5);
        var point = halfway.transformPosition(new Vector3f(0, 8, 0));
        assertEquals(point.x, point.y, 1e-4f);
        assertEquals(8, point.length(), 1e-4f);
    }

    @Test void missingAnchorKeepsTheOtherHandAndSwitchesOnlyItsActiveItem() {
        var warnings = new ArrayList<String>();
        var data = JsonParser.parseString("""
            {"version":1,"anchors":{"palm":{"bone":"Grip"},"broken":{"bone":"missing"},
                "invalid":{"bone":"Grip","locator":"test"},"bad":{"bone":"Grip","offset":[0,0,1e80]}},
             "right":{"anchor":"palm","items":{"minecraft:shield":
                {"hold":{"grip":[1,0,0]},"using":{"grip":[0,1,0]}}}},
             "left":{"anchor":"broken"}}
            """).getAsJsonObject();
        var rig = PlayerRig.read(data, a -> "Grip".equals(a.bone()), "palm"::equals, warnings::add);
        assertEquals(4, warnings.size());
        assertEquals(1, rig.anchors());
        assertNull(rig.left());
        assertEquals(1, rig.right().select("minecraft:shield", false).grip().x);
        assertEquals(1, rig.right().select("minecraft:shield", true).grip().y);
        assertNull(rig.right().select("minecraft:torch", true));
    }

    @Test void aliasesAloneDoNotChangeArmSelection() {
        var data = JsonParser.parseString("""
            {"version":1,"anchors":{"hat":{"bone":"Head","offset":[0,3,0]}}}
            """).getAsJsonObject();
        assertFalse(PlayerRig.read(data, a -> true, a -> true, a -> fail(a)).hasHands());
        data.addProperty("version", 2);
        assertThrows(IllegalArgumentException.class, () -> PlayerRig.read(data, a -> fail(), a -> true, a -> fail()));
    }

    @Test void malformedItemsAreLocalWarnings() {
        var warnings = new ArrayList<String>();
        var data = JsonParser.parseString("""
            {"version":1,"anchors":{"palm":{"locator":"RightHandLocator"}},
             "right":{"anchor":"palm","items":{
               "minecraft:bad":{"hold":{"grip":[0,0,0],"scale":99}},
               "minecraft:good":{"hold":{"grip":[0,0,0]}}
             }}}
            """).getAsJsonObject();
        var rig = PlayerRig.read(data, a -> true, Set.of("palm")::contains, warnings::add);
        assertNotNull(rig.right());
        assertNotNull(rig.right().select("minecraft:good", false));
        assertNull(rig.right().select("minecraft:bad", false));
        assertEquals(1, warnings.size());
    }
}
