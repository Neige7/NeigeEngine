package pers.neige.engine.client.effect.input;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** Local editor. Neither the keys captured here nor the player's choices are sent to the server. */
public final class KeyBindingScreen extends Screen {
    private static final int ROW = 23;
    private final @NonNull KeyProfile profile;
    private final @NonNull BiFunction<String, String, String> save;
    private final @NonNull List<String> categories;
    private final @NonNull List<String> steps = new ArrayList<>();
    private final @NonNull Set<Integer> pressed = new HashSet<>();
    private @NonNull List<String> ids = List.of();
    private @NonNull String editing = "", status = "";
    private int category, offset, rows, left, right, top, frames;

    public KeyBindingScreen(@NonNull KeyProfile profile, @NonNull BiFunction<String, String, String> save) {
        super(Component.literal("按键设置"));
        this.profile = profile;
        this.save = save;
        categories = profile.entries.values().stream().map(KeyProfile.Entry::category).distinct().toList();
        select(0);
    }

    private void select(int index) {
        category = Math.floorMod(index, categories.size());
        offset = 0;
        status = "";
        ids = profile.entries.keySet().stream()
            .filter(id -> profile.entries.get(id).category().equals(categories.get(category))).toList();
    }

    public boolean current(@Nullable KeyProfile active) { return active == profile; }

    @Override protected void init() {
        rows = Math.clamp((height - 92) / ROW, 1, 12);
        offset = Math.min(offset, Math.max(0, ids.size() - rows));
        left = Math.max(12, (width - 394) / 2);
        right = width - left;
        top = (height - rows * ROW - 76) / 2;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractRenderState(@NonNull GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        int bottom = top + 48 + rows * ROW;
        g.fill(0, 0, width, height, 0xb80b1017);
        g.fill(left - 7, top - 7, right + 7, bottom + 32, 0xff152332);
        g.text(font, "按键设置", left, top + 2, 0xff88e5d0);
        g.text(font, "Esc  " + (editing.isEmpty() ? "关闭" : "取消"), right - 49, top + 2, 0xffb3c6d8);
        button(g, left, top + 18, 24, "<", mx, my, false);
        button(g, right - 24, top + 18, 24, ">", mx, my, false);
        val title = font.plainSubstrByWidth((category + 1) + "/" + categories.size() + "  " + categories.get(category), right - left - 56);
        g.text(font, title, (width - font.width(title)) / 2, top + 24, 0xffffffff);
        val start = left + (right - left) / 3;
        String hover = "";
        for (int i = 0; i < rows && i + offset < ids.size(); i++) {
            val id = ids.get(i + offset);
            val entry = profile.entries.get(id);
            val y = top + 46 + i * ROW;
            val active = id.equals(editing);
            val label = profile.label(id);
            if (my >= y && my < y + 20 && mx >= left && mx < right) hover = entry.name() + "  " + label;
            g.text(font, font.plainSubstrByWidth(entry.name(), start - left - 5), left, y + 6, 0xffd6e8f8);
            if (entry.editable()) {
                button(g, start, y, right - start - 42, active ? "输入第 " + (steps.size() + 1) + "/" + entry.length() + " 键" : label,
                    mx, my, active);
                button(g, right - 38, y, 38, "重置", mx, my, false);
            } else {
                g.text(font, font.plainSubstrByWidth(label, right - start - 42), start + 3, y + 6, 0xffb3c6d8);
                g.text(font, "固定", right - 30, y + 6, 0xff9bafbe);
            }
        }
        val hint = editing.isEmpty() ? (status.isEmpty() ? hover : status) : "按键盘或鼠标键，Esc 取消";
        g.text(font, font.plainSubstrByWidth(hint, right - left), left, bottom, 0xffffd594);
        val footer = (offset + 1) + "–" + Math.min(offset + rows, ids.size()) + " / " + ids.size()
            + (ids.size() > rows ? "   滚轮翻页" : "") + "   点击按键修改";
        g.text(font, footer, left, bottom + 14, 0xffb3c6d8);
        frames++;
    }

    private void button(@NonNull GuiGraphicsExtractor g, int x, int y, int w, @NonNull String label,
                        int mx, int my, boolean active) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + 20;
        g.fill(x, y, x + w, y + 20, active ? 0xff207f72 : hover ? 0xff45667e : 0xff2b4155);
        val text = font.plainSubstrByWidth(label, w - 4);
        g.text(font, text, x + (w - font.width(text)) / 2, y + 6, 0xffffffff);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (editing.isEmpty()) offset = Math.clamp(offset - (int) Math.signum(dy), 0, Math.max(0, ids.size() - rows));
        return true;
    }

    @Override public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean twice) {
        if (!editing.isEmpty()) {
            capture(InputConstants.Type.MOUSE.getOrCreate(event.button()).getName());
            return true;
        }
        val x = event.x();
        val y = event.y() - top;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || x < left || x >= right) return false;
        if (y >= 18 && y < 38 && (x < left + 24 || x >= right - 24)) {
            select(category + (x < left + 24 ? -1 : 1));
            return true;
        }
        if (y < 46 || y >= 46 + ROW * rows || (y - 46) % ROW >= 20) return false;
        int index = offset + (int) (y - 46) / ROW;
        if (index >= ids.size() || x < left + (right - left) / 3) return false;
        val id = ids.get(index);
        if (!profile.entries.get(id).editable()) status = "服务端已固定此按键。";
        else if (x >= right - 38) status = save.apply(id, null);
        else if (x < right - 42) editing = id;
        return true;
    }

    @Override public boolean keyPressed(@NonNull KeyEvent event) {
        if (editing.isEmpty()) return super.keyPressed(event);
        if (event.key() == InputConstants.KEY_ESCAPE) {
            status = "";
            finish();
        } else if (pressed.add(event.key())) capture(InputConstants.getKey(event).getName());
        return true;
    }

    @Override public boolean keyReleased(@NonNull KeyEvent event) {
        return pressed.remove(event.key()) || super.keyReleased(event);
    }

    private void capture(@NonNull String name) {
        steps.add(name);
        if (steps.size() < profile.entries.get(editing).length()) return;
        status = save.apply(editing, String.join(" ", steps));
        finish();
    }

    private void finish() {
        editing = "";
        steps.clear();
        pressed.clear();
    }

    public @NonNull JsonObject state() {
        val state = new JsonObject();
        state.addProperty("frames", frames);
        state.addProperty("category", categories.get(category));
        state.addProperty("categories", categories.size());
        state.addProperty("editing", editing);
        state.addProperty("next-x", right - 12);
        state.addProperty("next-y", top + 28);
        state.addProperty("edit-x", width / 2);
        state.addProperty("reset-x", right - 19);
        val visible = new JsonObject();
        for (int i = 0; i < rows && i + offset < ids.size(); i++) visible.addProperty(ids.get(i + offset), top + 56 + i * ROW);
        state.add("rows", visible);
        return state;
    }
}
