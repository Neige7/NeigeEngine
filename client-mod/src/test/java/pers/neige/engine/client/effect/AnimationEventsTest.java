package pers.neige.engine.client.effect;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AnimationEventsTest {
    @Test void tolerantModelLoaderDoesNotPlayAnArbitraryPrefixOfOverBudgetEvents() {
        val data = JsonParser.parseString("""
            {"animation_length":1,"particle_effects":{"0":[]},"bones":{"root":{"scale":2}}}
            """).getAsJsonObject();
        val rows = data.getAsJsonObject("particle_effects").getAsJsonArray("0");
        for (int i = 0; i < 513; i++) rows.add(JsonParser.parseString("{\"effect\":\"flash\"}"));
        val warnings = new ArrayList<String>();
        val clip = AnimationClip.parse(data, warnings::add);
        assertTrue(clip.cues().isEmpty());
        assertTrue(clip.bones().containsKey("root"));
        assertEquals(1, warnings.size());
    }

    @Test
    void bindingIsIndependentPerCueAndSurvivesLoops() {
        val data = JsonParser.parseString("""
            {"animation_length": 0.1, "loop": true,
             "particle_effects": {
               "0": [{"effect": "trail", "locator": "tip"},
                     {"effect": "dust", "locator": "tip", "bind_to_actor": false}],
               "0.04": {"effect": "pulse", "bind_to_actor": true}},
             "sound_effects": {"0.04": {"effect": "chime", "bind_to_actor": false}}}
            """).getAsJsonObject();
        val clip = AnimationClip.parse(data, 4);
        val fired = new ArrayList<AnimationClip.Cue>();
        clip.events(-1, 0, fired::add);
        clip.events(0, 0, fired::add);
        clip.events(0, 3, fired::add);
        assertEquals(8, fired.size());
        assertEquals(fired.subList(0, 4), fired.subList(4, 8));
        assertEquals(new AnimationClip.Cue(0, "particle", "trail", "tip"), fired.get(0));
        assertEquals(new AnimationClip.Cue(0, "particle", "dust", "tip", false), fired.get(1));
        assertTrue(fired.get(2).bindToActor());
        assertTrue(fired.get(3).bindToActor());
    }

    @Test
    void particleBindingIsABoolean() {
        val data = JsonParser.parseString("""
            {"animation_length": 1, "particle_effects": {"0": {"effect": "dust"}}}
            """).getAsJsonObject();
        val event = data.getAsJsonObject("particle_effects").getAsJsonObject("0");
        for (String invalid : new String[]{"0", "null", "\"false\"", "{}", "[]"}) {
            event.add("bind_to_actor", JsonParser.parseString(invalid));
            assertThrows(IllegalArgumentException.class, () -> AnimationClip.parse(data));
        }
    }

    @Test
    void clipLimitCountsRowsAcrossBothEventTypesAndIgnoresAssetOverrides() {
        val clip = JsonParser.parseString("""
            {"animation_length": 1, "maxAnimationEvents": 512,
             "sound_effects": {"0.5": {"effect": "chime"}}, "particle_effects": {}}
            """).getAsJsonObject();
        val rows = new JsonArray();
        clip.getAsJsonObject("particle_effects").add("0", rows);
        for (int i = 0; i < 511; i++) {
            val row = new JsonObject();
            row.addProperty("effect", "spark" + i);
            rows.add(row);
            if (i == 126) assertEquals(128, AnimationClip.parse(clip, 128).cues().size());
            if (i == 127) assertThrows(IllegalArgumentException.class, () -> AnimationClip.parse(clip, 128));
        }
        val parsed = AnimationClip.parse(clip, 512);
        val fired = new ArrayList<String>();
        parsed.events(-1, 0, cue -> fired.add(cue.effect()));
        parsed.events(0, 10, cue -> fired.add(cue.effect()));
        assertEquals(512, fired.size());
        assertEquals("spark0", fired.get(0));
        assertEquals("spark510", fired.get(510));
        assertEquals("chime", fired.get(511));
        rows.add(rows.get(0));
        assertThrows(IllegalArgumentException.class, () -> AnimationClip.parse(clip, 512));
    }
}
