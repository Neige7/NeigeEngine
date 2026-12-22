package pers.neige.engine.client.effect.world.blockbench;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.val;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.AnimationClip;

import static org.junit.jupiter.api.Assertions.*;

class BlockbenchProjectTest {
    private static final @NonNull String FILE = "demo:models/prism.bbmodel";

    private static @NonNull JsonObject sample() throws IOException {
        try (val input = BlockbenchProjectTest.class.getResourceAsStream("/assets/neigeengine/models/prism.bbmodel")) {
            return JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static @NonNull BlockbenchProject parse(@NonNull JsonObject json, int bones, int cubes) throws IOException {
        return new BlockbenchProject(json.toString().getBytes(StandardCharsets.UTF_8), FILE, "",
            path -> fail("unexpected external texture " + path), bones, cubes);
    }

    private static @NonNull BlockbenchProject parse(@NonNull JsonObject json) throws IOException {
        return parse(json, 256, 2048);
    }

    private static @NonNull JsonObject element(@NonNull JsonObject project, int index) {
        return project.getAsJsonArray("elements").get(index).getAsJsonObject();
    }

    private static @NonNull JsonObject root(@NonNull JsonObject project) {
        return project.getAsJsonArray("outliner").get(0).getAsJsonObject();
    }

    private static @NonNull JsonArray keys(@NonNull JsonObject project) {
        val id = root(project).get("uuid").getAsString();
        return project.getAsJsonArray("animations").get(0).getAsJsonObject().getAsJsonObject("animators")
            .getAsJsonObject(id).getAsJsonArray("keyframes");
    }

    private static @NonNull BlockbenchProject.Joint joint(@NonNull BlockbenchProject project, @NonNull String name) {
        return project.joints.stream().filter(j -> name.equals(j.name())).findFirst().orElseThrow();
    }

    private static @NonNull Vector3f at(@NonNull AnimationClip.Track track, float time) {
        val output = new Vector3f();
        track.sample(time, output);
        return output;
    }

    @Test void shippedModelHasTwoMaterialsOneSkeletonAndThreeActions() throws IOException {
        val project = parse(sample(), 2, 5);
        val root = joint(project, "root");
        val ring = joint(project, "ring");
        assertNull(root.parent());
        assertEquals("root", ring.parent());
        assertEquals(new Vector3f(0, 4, 0), root.pivot());
        assertEquals(6 * 23, root.faces().length);
        assertEquals(24 * 23, ring.faces().length);
        assertEquals("ring", project.markers.get("tip").joint());
        assertEquals(-90, project.markers.get("tip").rotation().z);
        assertEquals(4, project.markers.size());
        assertEquals(2, project.sheet.images.size());
        assertEquals(16, project.sheet.width);
        assertEquals(24, project.sheet.height);
        for (val joint : project.joints) {
            val data = joint.faces();
            for (int i = 0; i < data.length; i += 23) {
                assertEquals(1f, new Vector3f(data[i], data[i+1], data[i+2]).length(), .00001f);
                for (int j = i + 6; j < i + 23; j += 5) {
                    assertTrue(data[j] >= 0 && data[j] <= 1);
                    assertTrue(joint == root ? data[j+1] < 2f/3 : data[j+1] > 2f/3);
                }
                if (joint == root) assertArrayEquals(Arrays.copyOfRange(data, i + 13, i + 18),
                    Arrays.copyOfRange(data, i + 18, i + 23));
            }
        }
        assertEquals(12, root.faces()[4]); // Mesh coordinates are local to the element.
        assertEquals(3, project.clips.size());
        val spin = project.clips.get("spin");
        assertEquals(1, spin.time(5));
        assertEquals(180, at(spin.bones().get("ring").rotation(), 1).x);
        assertEquals(2, at(spin.bones().get("root").position(), 1).y);
        assertEquals(1.35f, at(project.clips.get("pulse").bones().get("root").scale(), .5f).x);
        assertEquals(.3f, project.clips.get("slash").time(1));
    }

    @Test void fourUsesInlineGroupsGlobalResolutionAndOldSigns() throws IOException {
        val file = sample();
        file.getAsJsonObject("meta").addProperty("format_version", "4.8");
        val root = root(file);
        val ring = root.getAsJsonArray("children").get(2).getAsJsonObject();
        val groups = file.remove("groups").getAsJsonArray();
        groups.get(0).getAsJsonObject().entrySet().forEach(e -> root.add(e.getKey(), e.getValue()));
        groups.get(1).getAsJsonObject().entrySet().forEach(e -> ring.add(e.getKey(), e.getValue()));
        for (val texture : file.getAsJsonArray("textures")) {
            texture.getAsJsonObject().remove("uv_width");
            texture.getAsJsonObject().remove("uv_height");
        }
        val point = keys(file).get(1).getAsJsonObject().getAsJsonArray("data_points").get(0).getAsJsonObject();
        point.addProperty("x", "-7.5");
        point.addProperty("z", "3");
        val project = parse(file);
        assertEquals("root", joint(project, "ring").parent());
        val spin = project.clips.get("spin");
        assertEquals(new Vector3f(7.5f, 2, 3), at(spin.bones().get("root").position(), 1));
        assertEquals(-180, at(spin.bones().get("root").rotation(), 1).y);
        assertEquals(-180, at(spin.bones().get("ring").rotation(), 1).x);
        assertEquals(20, at(project.clips.get("slash").bones().get("ring").rotation(), 0).z);
        assertEquals(.8f, at(project.clips.get("pulse").bones().get("root").scale(), 0).x);
        // The west face is rotated 180 degrees, so the first corner has the larger U.
        assertEquals(.25f, joint(project, "ring").faces()[6], .0001f);
        assertEquals(0, joint(project, "ring").faces()[11], .0001f);
    }

    private static @NonNull JsonObject single(@NonNull String part) {
        return JsonParser.parseString("""
            {"meta":{"model_format":"free","format_version":"5.0"},"outliner":["a"],"elements":[%s]}
            """.formatted(part)).getAsJsonObject();
    }

    @Test void crossedQuadKeepsVertexUvsAndRotation() throws IOException {
        val file = single("""
            {"uuid":"a","type":"mesh","origin":[3,4,5],"rotation":[0,0,90],
             "vertices":{"a":[0,0,0],"b":[1,0,0],"c":[0,1,0],"d":[1,1,0]},
             "faces":{"outline":{"vertices":["b","a"]},"panel":{"vertices":["a","b","c","d"],
             "uv":{"a":[0,0],"b":[16,0],"c":[0,16],"d":[16,16]},"texture":0}}}
            """);
        file.add("textures", sample().get("textures"));
        val project = parse(file);
        val face = project.joints.get(0).faces();
        assertEquals(23, face.length);
        assertArrayEquals(new float[]{0,0,1, 2,4,5,0,1, 3,4,5,0,0, 3,5,5,1,0, 2,5,5,1,1}, face, .00001f);
        assertEquals(1, project.sheet.images.size());
    }

    @Test void cubeRotationFlipBoxUvAndOmittedFaces() throws IOException {
        val file = single("""
            {"uuid":"a","from":[0,0,0],"to":[2,4,2],"origin":[1,2,1],"stretch":[2,1,1],
             "faces":{"west":{"uv":[6,1,2,5],"texture":0,"rotation":90},"north":{"texture":null},
                      "south":{"enabled":false,"texture":0}}}
            """);
        file.add("textures", sample().get("textures"));
        val face = parse(file).joints.get(0).faces();
        assertEquals(23, face.length);
        assertEquals(-1, face[3]);
        assertEquals(2f/16, face[6]);
        assertEquals(5f/16, face[7]);
        assertEquals(1f/16, face[12]);
        val part = element(file, 0);
        part.addProperty("box_uv", true);
        part.addProperty("mirror_uv", true);
        part.getAsJsonObject("faces").getAsJsonObject("west").remove("rotation");
        part.add("uv_offset", JsonParser.parseString("[2,1]"));
        val box = parse(file).joints.get(0).faces();
        assertEquals(4f/16, box[6]);
        assertEquals(2f/16, box[11]);
        assertEquals(7f/16, box[7]);
        // Generic Model box UVs discard fractional pixels without changing the actual shape.
        part.add("to", JsonParser.parseString("[2.8,4.75,2.8]"));
        val fractional = parse(file).joints.get(0).faces();
        assertEquals(4f/16, fractional[6]);
        assertEquals(7f/16, fractional[7]);
        assertEquals(2.8f, fractional[10], .00001f);
    }

    @Test void uuidFacesResolveByTextureIdentity() throws IOException {
        val file = sample();
        val face = element(file, 0).getAsJsonObject("faces").getAsJsonObject("f0");
        val textures = file.getAsJsonArray("textures");
        face.add("texture", textures.get(0).getAsJsonObject().get("uuid"));
        assertArrayEquals(joint(parse(sample()), "root").faces(), joint(parse(file), "root").faces());
        face.addProperty("texture", "absent");
        assertThrows(IllegalArgumentException.class, () -> parse(file));
    }

    @Test void relativePngIsNamespaceBoundAndOverrideIsLoadedOnce() throws IOException {
        val file = sample();
        val image = file.getAsJsonArray("textures").get(0).getAsJsonObject();
        val png = Base64.getDecoder().decode(image.remove("source").getAsString().split(",")[1]);
        image.addProperty("path", "C:/editor/ignored.png");
        image.addProperty("relative_path", "../colors/blue.png");
        val paths = new ArrayList<String>();
        BlockbenchProject.PngSource source = path -> { paths.add(path); return png; };
        new BlockbenchProject(file.toString().getBytes(StandardCharsets.UTF_8), FILE, "", source, 2, 5);
        assertEquals(List.of("demo:colors/blue.png"), paths);
        paths.clear();
        val project = new BlockbenchProject(file.toString().getBytes(StandardCharsets.UTF_8), FILE,
            "demo:skin.png", source, 2, 5);
        assertEquals(List.of("demo:skin.png"), paths);
        assertEquals(1, project.sheet.images.size());
        for (val path : List.of("../../outside.png", "https://host/a.png", "file:///editor.png", "/tmp/a.png", "a.exe")) {
            image.addProperty("relative_path", path);
            assertThrows(IllegalArgumentException.class, () -> parse(file));
        }
    }

    @Test void splitKeysStepSplineBezierAndCues() throws IOException {
        val file = sample();
        val frames = keys(file);
        val first = frames.get(0).getAsJsonObject();
        val second = frames.get(1).getAsJsonObject();
        first.addProperty("interpolation", "step");
        second.getAsJsonArray("data_points").add(JsonParser.parseString("{\"y\":6}"));
        var track = parse(file).clips.get("spin").bones().get("root").position();
        assertEquals(0, at(track, .999f).y);
        assertEquals(2, at(track, 1).y);
        assertEquals(6, at(track, Math.nextUp(1f)).y);
        assertTrue(at(track, 1.5f).y > 2);
        second.getAsJsonArray("data_points").remove(1);
        first.addProperty("interpolation", "bezier");
        second.addProperty("interpolation", "bezier");
        first.add("bezier_right_value", JsonParser.parseString("[0,4,0]"));
        val animation = file.getAsJsonArray("animations").get(0).getAsJsonObject();
        animation.getAsJsonObject("animators").add("effects", JsonParser.parseString("""
            {"keyframes":[{"channel":"sound","time":0.2,"data_points":[{"effect":"chime","locator":"tip"}]},
                          {"channel":"particle","time":0,"data_points":[{"effect":"spark"}]},
                          {"channel":"timeline","time":0,"data_points":[{"script":"never()"}]}]}
            """));
        val clip = parse(file).clips.get("spin");
        assertEquals(2.5f, at(clip.bones().get("root").position(), .5f).y, .001f);
        val fired = new ArrayList<AnimationClip.Cue>();
        clip.events(-1, 42, fired::add);
        assertEquals(List.of("spark", "chime", "spark"), fired.stream().map(AnimationClip.Cue::effect).toList());
        assertEquals("tip", fired.get(1).locator());
    }

    @Test void unsupportedTrackDoesNotDiscardSiblings() throws IOException {
        val file = sample();
        keys(file).get(1).getAsJsonObject().getAsJsonArray("data_points").get(0).getAsJsonObject()
            .addProperty("y", "query.time");
        val project = parse(file);
        assertTrue(project.warnings.get(0).contains("spin.root.position"));
        val clip = project.clips.get("spin");
        assertTrue(clip.bones().containsKey("ring"));
        assertEquals(0, at(clip.bones().get("root").position(), 1).y);
        val duplicate = sample();
        keys(duplicate).get(1).getAsJsonObject().addProperty("time", 0);
        assertTrue(parse(duplicate).warnings.get(0).contains("duplicate keyframe time"));
    }

    @Test void invalidInputsFailBeforeUpload() throws IOException {
        assertThrows(IllegalArgumentException.class, () -> parse(sample(), 1, 8));
        assertThrows(IllegalArgumentException.class, () -> parse(sample(), 3, 4)); // Total mesh + cube budget.
        assertThrows(IllegalArgumentException.class, () -> new BlockbenchProject(
            new byte[BlockbenchProject.MAX_BYTES + 1], FILE, "", path -> fail(), 1, 1));
        for (Consumer<JsonObject> change : List.<Consumer<JsonObject>>of(
            f -> f.getAsJsonObject("meta").addProperty("model_format", "java_block"),
            f -> f.getAsJsonObject("meta").addProperty("format_version", "6.0"),
            f -> root(f).getAsJsonArray("children").add("missing"),
            f -> root(f).getAsJsonArray("children").add(element(f, 0).get("uuid")),
            f -> root(f).getAsJsonArray("children").add(JsonParser.parseString("{\"uuid\":" + root(f).get("uuid") + "}")),
            f -> f.getAsJsonArray("groups").get(1).getAsJsonObject().addProperty("name", "root"),
            f -> element(f, 6).addProperty("name", "sit0"),
            f -> element(f, 0).getAsJsonObject("vertices").remove("a"),
            f -> f.getAsJsonArray("textures").add(f.getAsJsonArray("textures").get(0).deepCopy()),
            f -> element(f, 0).getAsJsonObject("faces").getAsJsonObject("f0").addProperty("texture", 2),
            f -> element(f, 1).getAsJsonObject("faces").getAsJsonObject("up").addProperty("rotation", 45),
            f -> f.getAsJsonArray("textures").get(0).getAsJsonObject().addProperty("source", "data:image/png;base64,AAAA"),
            f -> f.getAsJsonArray("textures").get(1).getAsJsonObject().addProperty("uv_height", 0))) {
            val file = sample();
            change.accept(file);
            assertThrows(IllegalArgumentException.class, () -> parse(file));
        }
    }

    @Test void hiddenBranchesAreSkippedAndUntexturedSurfacesAreWhite() throws IOException {
        val file = sample();
        file.getAsJsonArray("groups").get(1).getAsJsonObject().addProperty("export", false);
        val project = parse(file);
        assertEquals(1, project.joints.size());
        assertEquals(1, project.sheet.images.size());
        assertEquals(1, project.markers.size());
        assertFalse(project.clips.get("spin").bones().containsKey("ring"));
        val plain = parse(single("""
            {"uuid":"a","from":[0,0,0],"to":[2,2,2],"faces":{"up":{"uv":[0,0,2,2]}}}
            """));
        assertNull(plain.sheet.images.get(0).png);
        assertEquals(.5f, plain.joints.get(0).faces()[6]);
    }
}
