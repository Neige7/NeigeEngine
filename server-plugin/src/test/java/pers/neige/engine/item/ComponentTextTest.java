package pers.neige.engine.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import lombok.NonNull;
import lombok.val;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class ComponentTextTest {
    @Test
    void inheritsDecorationsAndReappliesThemAfterChangingColor() {
        val value = Component.empty().append(Component.literal("A").withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
            .append(Component.literal("B").withStyle(ChatFormatting.ITALIC))
            .append(Component.literal("C").withColor(0x12abef)).append("D")).append("E");
        assertEquals("§c§lA§oB§x§1§2§a§b§e§f§lC§c§lD§rE", ComponentText.render(value, false));
        assertEquals("ABCDE", ComponentText.render(value, true));
        assertEquals("plain", ComponentText.render(Component.literal("plain"), false));
    }

    @Test
    void clearsIndividualFlagsAndRestoresTheParentEvenWithoutColor() {
        val value = Component.literal("A").withStyle(ChatFormatting.BOLD, ChatFormatting.STRIKETHROUGH,
                ChatFormatting.UNDERLINE, ChatFormatting.ITALIC, ChatFormatting.OBFUSCATED)
            .append(Component.literal("B").withStyle(s -> s.withBold(false).withStrikethrough(false)))
            .append("C");
        assertEquals("§k§l§m§n§oA§r§k§n§oB§l§mC", ComponentText.render(value, false));
        assertEquals("ABC", ComponentText.render(value, true));
    }

    @Test
    void defaultTranslationAndFallbackHaveTheSameArgumentAndColorRules() {
        val colored = Component.literal("X").withStyle(ChatFormatting.BLUE);
        val value = Component.translatableWithFallback("test.neige.missing", "%2$s %% %1$s %s.", colored, 7)
            .withStyle(ChatFormatting.GREEN);
        assertEquals("§a7 % §9X§a §9X§a.", ComponentText.render(value, false));
        assertEquals("7 % X X.", ComponentText.render(value, true));
        assertEquals("<X> hi", ComponentText.render(Component.translatable("chat.type.text", colored, "hi"), true));
        assertEquals("test.neige.missing", ComponentText.render(Component.translatable("test.neige.missing"), true));
    }

    @Test
    void readsListValuesWithoutSnbtSuffixesOrLossOfPrecision() {
        val tag = new CompoundTag();
        val floats = new ListTag();
        floats.add(FloatTag.valueOf(1.2f));
        tag.put("floats", floats);
        tag.putLong("number", 9007199254740993L);
        assertEquals("1.2", ItemComponentView.string(ItemComponentView.descend(tag, List.of("floats", "0"), 0)));
        assertEquals("9007199254740993", ItemComponentView.string(ItemComponentView.descend(tag, List.of("number"), 0)));
        for (val invalid : List.of("1", "-1", "", "x")) {
            assertNull(ItemComponentView.descend(tag, List.of("floats", invalid), 0));
        }
    }

    @Test
    void comparesBothTextModesWithoutAClockThreshold() {
        val value = Component.empty();
        for (int i = 0; i < 8; i++) value.append(Component.literal("sample").withColor(0xabcdef + i));
        val colored = ComponentText.render(value, false);
        val plain = ComponentText.render(value, true);
        assertEquals(8 * (6 + 14), colored.length());
        assertEquals(8 * 6, plain.length());
        for (int round = 0; round < 4; round++) {
            measure(value, round % 2 == 0, colored, plain);
            measure(value, round % 2 != 0, colored, plain);
        }
    }

    private static void measure(@NonNull Component value, boolean ignoreColor, @NonNull String colored, @NonNull String plain) {
        val start = System.nanoTime();
        long total = 0;
        for (int i = 0; i < 10000; i++) total += ComponentText.render(value, ignoreColor).length();
        val elapsed = System.nanoTime() - start;
        assertEquals((ignoreColor ? plain : colored).length() * 10000L, total);
        System.out.printf("ignore-color=%s samples=10000 ns=%d chars=%d%n", ignoreColor, elapsed, total);
    }
}
