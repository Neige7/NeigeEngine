package pers.neige.engine.common.nbt;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ItemNodeQueryTest {
    @Test void bracketsAndLegacySeparatorsRespectQuotedCharacters() {
        var labels = Map.of(
            List.of("item", "ui", "stats", "0", "label"), "速度",
            List.of("a.b", "x[1]", "key|part"), "escaped",
            List.of("a`b", "x.y", "0", "1"), "literal");
        for (var path : List.of("item.ui.stats[0].label", "item/ui/stats/0/label", "item`ui`stats`0`label")) {
            assertEquals("速度", ItemNodeQuery.resolve(false, path, q -> labels.get(ItemNbtPath.keys(q.path()))));
        }
        assertEquals("escaped", ItemNodeQuery.resolve(false, "a\\.b.x\\[1\\].key\\|part|fallback",
            q -> labels.get(ItemNbtPath.keys(q.path()))));
        assertEquals("literal", ItemNodeQuery.resolve(false, "a\\`b`x.y[0][1]",
            q -> labels.get(ItemNbtPath.keys(q.path()))));
    }

    @Test void preserveFullComponentIdsAndAllowExplicitNestedKeys() {
        var values = Map.of("mod:ui.name/path", "id", "mod:ui`name`path", "nested",
            "minecraft:custom_data`item`stats`1`label", "Row", "slot[0]", "key", "slot`0", "index");
        assertEquals("id", ItemNodeQuery.resolve(true, "mod:ui.name/path", q -> values.get(q.path())));
        assertEquals("nested", ItemNodeQuery.resolve(true, "mod:ui`name`path", q -> values.get(q.path())));
        assertEquals("Row", ItemNodeQuery.resolve(true, "minecraft:custom_data.item.stats[1].label",
            q -> values.get(q.path())));
        assertEquals("key", ItemNodeQuery.resolve(false, "slot[0]", q -> values.get(q.path())));
    }

    @Test void malformedIndicesAndMissingFieldsDoNotReturnAnUnrelatedValue() {
        for (var path : List.of("[0]", "rows[]", "rows[-1]", "rows[+1]", "rows[a]", "rows[0]x",
            "rows[0", "rows]", "rows.[1]", "rows[1]..value", "rows[2].")) {
            assertEquals("none", ItemNodeQuery.resolve(false, path + "|none", q -> fail(path)));
        }
        assertEquals("无", ItemNodeQuery.resolve(false, "rows[9].label|无", q -> null));
        assertEquals("", ItemNodeQuery.resolve(false, "missing", q -> null));
        assertEquals("", ItemNodeQuery.resolve(true, "empty|default", q -> ""));
    }
}
