package pers.neige.engine.client.effect;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AnimationEventsTest {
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
