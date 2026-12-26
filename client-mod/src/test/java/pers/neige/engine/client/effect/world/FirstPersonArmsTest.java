package pers.neige.engine.client.effect.world;

import com.google.gson.JsonParser;
import java.util.Set;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FirstPersonArmsTest {
    private static final String VALID = """
        {"version":1,"right":{"bone":"R","clip":"wave"},"left":{"bone":"L","scale":0.75}}
        """;

    private static FirstPersonArms parse(String input) {
        return FirstPersonArms.read(JsonParser.parseString(input).getAsJsonObject(), Set.of("L", "R"), Set.of("wave"));
    }

    @Test void authoredShoulderMapsToPhysicalArmAtEitherScale() {
        var arms = parse(VALID);
        for (boolean right : new boolean[] { true, false }) {
            var side = right ? arms.right() : arms.left();
            var pivot = new Vector3f(right ? 4.1f : -4.1f, 22, .1f);
            var view = new Matrix4f().translation(1, -2, -3);
            var expected = view.transformPosition(new Vector3f((right ? -5 : 5) / 16f, .125f, 0));
            side.position(view, right, pivot);
            assertTrue(expected.distance(view.transformPosition(new Vector3f(pivot))) < 1e-5);
            assertEquals(side.scale(), view.transformDirection(new Vector3f(0, -16, 0)).length(), 1e-5);
            assertTrue(view.determinant() > 0);
        }
    }

    @Test void wrongSideAndUnknownClipFailWithFieldNames() {
        for (String field : new String[] {"bone", "clip"}) {
            var json = JsonParser.parseString(VALID).getAsJsonObject();
            json.getAsJsonObject("right").addProperty(field, "missing");
            assertEquals("right." + field, assertThrows(IllegalArgumentException.class, () -> parse(json.toString())).getMessage());
        }
        assertThrows(IllegalArgumentException.class, () -> parse(VALID.replace("\"L\"", "\"R\"")));
    }

    @Test void rejectsUnboundedOrAmbiguousTransforms() {
        for (var field : new String[] {"\"scale\":0", "\"scale\":2.0001", "\"scale\":1e99", "\"scale\":\"1\"",
                "\"offset\":[0,17,0]", "\"rotation\":[1,2]", "\"offset\":null", "\"unknown\":true"}) {
            assertThrows(IllegalArgumentException.class, () -> parse(VALID.replace("\"scale\":0.75", field)), field);
        }
        assertThrows(IllegalArgumentException.class, () -> parse(VALID.replace("\"version\":1", "\"version\":1.5")));
    }

    @Test void independentOffsetsAndRotationRespectModelPixels() {
        var arm = parse(VALID.replace("\"scale\":0.75", "\"offset\":[1,0,0],\"rotation\":[0,0,90]")).left();
        var frame = arm.position(new Matrix4f(), false, new Vector3f());
        var point = frame.transformPosition(new Vector3f(0, 1, 0));
        assertTrue(point.distance(5f / 16, .125f, 0) < 1e-5);
    }
}
