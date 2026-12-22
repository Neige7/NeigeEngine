package pers.neige.engine.client.effect.world;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.Molang;
import pers.neige.engine.client.effect.world.blockbench.BlockbenchProject;

import static org.junit.jupiter.api.Assertions.*;

class AdvancedModelTest {
    private static @NonNull BlockbenchProject project() throws IOException {
        try (val stream = AdvancedModelTest.class.getResourceAsStream("/assets/neigeengine/models/aurora.bbmodel")) {
            return new BlockbenchProject(stream.readAllBytes(), "test:aurora.bbmodel", "", p -> fail(), 16, 16);
        }
    }

    @Test void queryAndVariableScopes() {
        val variables = new Molang.Variables();
        val query = new Molang.Query(10, 3, -2, 5, 20, 90, -30, 80, true, true, false, false, true);
        val context = new Molang.Context(query, variables);
        context.time = .5f;
        val expression = Molang.compile("temp.x = math.sin(q.anim_time*180); variable.y = v.y + t.x; return "
            + "q.is_on_ground && query.is_sneaking && !q.is_sprinting && q.health/q.max_health < 0.5 ? "
            + "v.y + math.clamp(q.ground_speed * 2, 0, 4) : 0;");
        assertEquals(5, expression.eval(context), .0001f);
        assertEquals(0, Molang.compile("t.x").eval(context));
        assertEquals(1, Molang.compile("v.y").eval(context));
        assertEquals(5, expression.eval(same(query, variables)), .0001f);
        assertEquals(1, Molang.compile("v.y").eval(new Molang.Context(Molang.Query.clock(11), variables)));
        assertEquals(0, Molang.compile("v.y").eval(new Molang.Context(query, new Molang.Variables())));
        assertEquals(10, Molang.compile("q.head_y_rotation - q.body_y_rotation").eval(context));
        assertEquals(-32, Molang.compile("q.head_x_rotation + q.vertical_speed").eval(context));
        assertEquals(1, Molang.compile("q.is_alive && q.is_moving && !q.is_swimming && query.life_time == 10").eval(context));
    }

    @Test void repeatedPassesPreserveWritesAndBoundDistinctNamesAcrossFrames() {
        val variables = new Molang.Variables();
        val count = Molang.compile("v.count = v.count + 1; return v.count;");
        val first = Molang.Query.clock(0);
        assertEquals(1, count.eval(same(first, variables)));
        assertEquals(1, count.eval(same(first, variables)));
        // A locator may sample a different subset of bones after the mesh and glow passes.
        assertEquals(0, Molang.compile("q.life_time").eval(same(first, variables)));
        val next = same(Molang.Query.clock(1), variables);
        assertEquals(2, count.eval(next));
        for (int i = 0; i < 64; i++) Molang.compile("v.a" + i + " = 1;").eval(next);
        val last = same(Molang.Query.clock(2), variables);
        for (int i = 64; i < 128; i++) Molang.compile("v.a" + i + " = 1;").eval(last);
        assertEquals(1, Molang.compile("v.a126").eval(last));
        assertEquals(0, Molang.compile("v.a127").eval(last));
        assertEquals(3, count.eval(last));
        assertEquals(3, Molang.compile("v.count").eval(same(Molang.Query.clock(3), variables)));
    }

    private static Molang.@NonNull Context same(Molang.@NonNull Query q, Molang.@NonNull Variables variables) {
        val other = new Molang.Context(q, variables);
        other.time = .5f;
        return other;
    }

    @Test void expressionBoundsAndPrecedence() {
        val c = new Molang.Context(Molang.Query.clock(0), new Molang.Variables());
        assertEquals(7, Molang.compile("1+2*3").eval(c));
        assertEquals(-3, Molang.compile("1-2-2").eval(c));
        assertEquals(10, Molang.compile("false ? 1 : 0 ? 2 : math.pow(2,3) + math.abs(-2)").eval(c));
        assertEquals(-45, Molang.compile("math.atan2(-1, 1)").eval(c), .001);
        assertEquals(180, Molang.compile("math.lerprotate(170,-170,0.5)").eval(c), .001);
        assertEquals(0, Molang.compile("math.sqrt(-1)").eval(c));
        assertEquals(0, Molang.compile("1 / 0").eval(c));
        assertEquals(0, Molang.compile("0 && math.sqrt(-1)").eval(c));
        for (val bad : List.of("", "q.unknown", "math.sin()", "q.health = 20", "math.sin(0, 1)", "java.lang.System.exit(0)",
            "loop(10, 1)", "q.anim_time +", "!".repeat(60) + "0", "1+".repeat(130) + "0", "1".repeat(1025))) {
            assertThrows(IllegalArgumentException.class, () -> Molang.compile(bad));
        }
    }

    @Test void bedrockExpressionsAndPartialFailure() {
        val data = JsonParser.parseString("""
            {"animation_length":2,"bones":{"root":{
              "position":{"0":["q.anim_time",1,2],"1":{"pre":[2,3,4],"post":[8,9,10]}},
              "scale":"math.cos(query.anim_time * 90) + 1","rotation":["q.no_such_query",0,0]}}}
            """).getAsJsonObject();
        val warnings = new ArrayList<String>();
        val bone = AnimationClip.parse(data, warnings::add).bones().get("root");
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("root.rotation"));
        val output = new Vector3f();
        bone.position().sample(.5f, output);
        assertEquals(new Vector3f(1.25f, 2, 3), output);
        bone.position().sample(Math.nextDown(1f), output);
        assertTrue(output.equals(new Vector3f(2, 3, 4), 1e-6f));
        bone.position().sample(1, output);
        assertEquals(new Vector3f(8, 9, 10), output);
        bone.position().sample(1.5f, output);
        assertEquals(new Vector3f(8, 9, 10), output);
        bone.scale().sample(0, output);
        assertEquals(new Vector3f(2), output);
        bone.rotation().sample(1, output);
        assertEquals(new Vector3f(), output);
    }

    @Test void globalQuaternionCancelsOnlyModelParent() throws IOException {
        val project = project();
        assertEquals(List.of(), project.warnings);
        val clip = project.clips.get("spin");
        val track = clip.bones().get("ring").rotation();
        assertTrue(track.global() && track.quaternion());
        val rotation = new Vector3f();
        track.sample(.5f, rotation);
        assertEquals(180, Math.abs(rotation.x), .001);
        val pose = new ModelPose(clip, .5f, null, Set.of(), "", Map.of(), 0, 0);
        val transforms = new ModelTransforms();
        val matrix = new Matrix4f().rotateZ((float) Math.PI * .5f);
        transforms.joint(matrix, "root", new Vector3f(), new Vector3f(), pose, null, 0, true);
        transforms.joint(matrix, "ring", new Vector3f(), new Vector3f(), pose, null, 1, true);
        assertTrue(matrix.transformDirection(new Vector3f(0, 1, 0)).equals(new Vector3f(1, 0, 0), .0001f));
        assertTrue(matrix.transformDirection(new Vector3f(1, 0, 0)).equals(new Vector3f(0, 1, 0), .0001f));
        clip.bones().get("root").rotation().sample(1, rotation);
        assertEquals(180, rotation.y);
    }

    @Test void bindPoseSkinDeformsAndRestoresWithoutChangingSource() throws IOException {
        val project = project();
        val skin = project.skins.get("skeleton");
        assertEquals(2, skin.bones.size());
        val mesh = project.joints.stream().filter(j -> j.name().equals("skeleton")).findFirst().orElseThrow().faces();
        val saved = mesh.clone();
        val transforms = new ModelTransforms();
        val rest = new ModelPose(null, 0, null, Set.of(), "", Map.of(), 0, 0);
        assertArrayEquals(saved, transforms.skin(skin, mesh, rest, rest, null, 0), .0001f);
        val pose = new ModelPose(project.clips.get("spin"), .5f, null, Set.of(), "", Map.of(), 0, 0);
        val deformed = transforms.skin(skin, mesh, pose, pose, pose.context(), 0);
        assertEquals(-8 * Math.sin(Math.toRadians(32)), deformed[3], .0001);
        assertEquals(4 + 8 * Math.cos(Math.toRadians(32)), deformed[4], .0001);
        assertEquals(-4, deformed[3 * 23 + 4], .0001);
        assertNotEquals(saved[0], deformed[0]);
        assertArrayEquals(saved, mesh);
        assertArrayEquals(saved, transforms.skin(skin, mesh, rest, rest, null, 0), .0001f);
        val clock = project.surfaces.get("skeleton")[0];
        assertEquals(0, clock.offset(16, false));
        assertEquals(.5f, clock.offset(8, false));
        assertTrue(project.surfaces.get("ring")[0].glow());
        assertEquals(8192, project.sheet.width * project.sheet.height);
    }

    @Test void curveFallbackInvalidChannelsAndOptionalMaterial() throws IOException {
        try (val stream = AdvancedModelTest.class.getResourceAsStream("/assets/neigeengine/models/aurora.bbmodel")) {
            val json = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            val base = json.getAsJsonArray("textures").get(0).getAsJsonObject();
            base.addProperty("frame_order", "0:4 2:4");
            val mask = json.getAsJsonArray("textures").get(2).getAsJsonObject();
            mask.addProperty("pbr_channel", "mer");
            val clips = json.getAsJsonArray("animations");
            val first = clips.get(0).getAsJsonObject().getAsJsonObject("animators");
            val id = json.getAsJsonArray("groups").get(0).getAsJsonObject().get("uuid").getAsString();
            first.getAsJsonObject(id).getAsJsonArray("keyframes").get(0).getAsJsonObject().getAsJsonArray("data_points")
                .get(0).getAsJsonObject().addProperty("x", "q.anim_time * 2");
            clips.add(JsonParser.parseString("{\"name\":\"broken\",\"length\":-1}"));
            val parsed = new BlockbenchProject(json.toString().getBytes(StandardCharsets.UTF_8),
                "test:aurora.bbmodel", "", p -> fail(), 16, 16);
            assertEquals(3, parsed.warnings.size());
            assertTrue(parsed.clips.get("broken").bones().isEmpty());
            assertFalse(parsed.clips.get("pulse").bones().isEmpty());
            assertTrue(parsed.sheet.images.stream().anyMatch(tile -> tile.merColor != null));
            assertEquals(0, parsed.surfaces.get("skeleton")[0].offset(12, false));
            val point = new Vector3f();
            parsed.clips.get("spin").bones().get("root").position().sample(.5f, point);
            assertEquals(.5f, point.x);
            mask.addProperty("source", "data:image/png;base64,AAAA");
            val missing = new BlockbenchProject(json.toString().getBytes(StandardCharsets.UTF_8),
                "test:aurora.bbmodel", "", p -> fail(), 16, 16);
            assertFalse(missing.sheet.emissive);
            assertTrue(missing.warnings.stream().anyMatch(w -> w.contains("emissive/mer")));
        }
    }

    @Test void malformedOptionalTextureDataKeepsGeometryAndFirstFrame() throws IOException {
        try (val stream = AdvancedModelTest.class.getResourceAsStream("/assets/neigeengine/models/aurora.bbmodel")) {
            val json = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            val textures = json.getAsJsonArray("textures");
            textures.get(0).getAsJsonObject().add("frame_time", JsonParser.parseString("{}"));
            textures.get(2).getAsJsonObject().add("source", JsonParser.parseString("{}"));
            val result = new BlockbenchProject(json.toString().getBytes(StandardCharsets.UTF_8),
                "test:aurora.bbmodel", "", p -> fail(), 16, 16);
            assertEquals(2, result.warnings.size());
            assertFalse(result.sheet.emissive);
            assertEquals(0, result.surfaces.get("skeleton")[0].offset(8, false));
            assertEquals(30 * 23, result.joints.stream().mapToInt(j -> j.faces().length).sum());
        }
    }

    @Test void lengthInferenceAndBlendSnapshot() {
        val data = JsonParser.parseString("""
            {"loop":true,"bones":{"root":{"position":[0,"q.health",0],"scale":{"0":1,"3":2}},"other":5}}
            """).getAsJsonObject();
        val warnings = new ArrayList<String>();
        val clip = AnimationClip.parse(data, warnings::add);
        assertEquals(3, clip.duration());
        assertEquals(1, warnings.size());
        val c = new Molang.Context(new Molang.Query(7, 0, 0, 9, 10, 0, 0, 0, true, false, false, false, true),
            new Molang.Variables());
        assertEquals(9, BoneBlend.capture(clip, 0, null, c).get("root").position().y);
    }
}
