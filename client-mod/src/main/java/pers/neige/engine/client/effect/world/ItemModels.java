package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.gui.tooltip.ClientItemCondition;
import pers.neige.engine.common.item.ItemRule;
import pers.neige.engine.common.item.CostumeCommand;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.item.ItemComponentView;

/** Each view selects the first matching definition in configuration order. */
public final class ItemModels {
    private static final @NonNull List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
        EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private record Rule(@Nullable Item material, @NonNull ClientItemCondition matcher) {
        static @Nullable Rule compile(@NonNull NbtCompound def, boolean modern) {
            val section = def.getCompound("item-condition");
            val inline = section == null ? null : section.toJava();
            val expression = def.getString("rule", "");
            if (!def.contains("material")) {
                // An old server may send a material-less costume with unused conditions.
                if (!modern || !def.contains("item-condition") && !def.contains("rule")) return null;
                if (def.contains("item-condition") && (inline == null || inline.isEmpty())) {
                    throw new IllegalArgumentException("Invalid inline condition");
                }
                return new Rule(null, new ClientItemCondition(inline, null, ItemRule.compile(inline, expression), true));
            }
            val identifier = Identifier.tryParse(def.getString("material", "").toLowerCase(Locale.ROOT));
            val item = identifier == null ? null : BuiltInRegistries.ITEM.getValue(identifier);
            if (item == null || item == Items.AIR) throw new IllegalArgumentException("Invalid legacy material");
            return new Rule(item, new ClientItemCondition(inline, section == null ? def.getString("item-condition", "") : "",
                expression.isBlank() ? null : ItemRule.legacy(expression), false));
        }

        boolean matches(@NonNull ItemComponentView item) {
            return matcher.matches(item, NeigeEngineMod.getTOOLTIPS().getCatalog());
        }
    }
    private record Candidate(@NonNull Rule rule, @NonNull ModelView view) {}

    private final @NonNull Map<String, List<Candidate>> byView = new HashMap<>();
    private final @NonNull Map<String, List<Rule>> hidden = new HashMap<>();
    private final @NonNull Map<String, ModelView> views = new LinkedHashMap<>();
    private final @NonNull Map<UUID, Map<String, CostumeLayer>> costumes = new HashMap<>();
    private final @NonNull CostumeTextures textures = new CostumeTextures();
    private @NonNull NbtCompound source = new NbtCompound();
    private boolean modern;
    private int rejected, fallback;
    float time;

    void clear() {
        HeldMotion.clear();
        costumes.clear();
        clearRules();
    }

    public void clearCostumes() {
        costumes.clear();
        textures.clear();
    }

    private void clearRules() {
        textures.clear();
        byView.clear();
        hidden.clear();
        views.clear();
        rejected = fallback = 0;
        source = new NbtCompound();
    }

    public void load(@NonNull WorldEffects world, @NonNull NbtCompound presets, @Nullable NbtCompound data, boolean modern) {
        clearRules();
        this.modern = modern;
        if (data == null) return;
        source = data;
        for (val id : data.values().keySet()) {
            val def = data.getCompound(id);
            if (def == null || !def.getBoolean("enabled", true)) continue;
            val list = def.getCompound("views");
            if (list == null) continue;
            final Rule rule;
            try {
                rule = Rule.compile(def, modern);
            } catch (IllegalArgumentException invalid) {
                rejected++;
                continue;
            }
            for (val name : list.values().keySet()) {
                try {
                    val view = list.getCompound(name);
                    if (view.getBoolean("hidden", false)) {
                        if (rule == null || view.contains("preset") || !java.util.Set.of("first-person", "third-person",
                                "first-person-left", "first-person-right", "third-person-left", "third-person-right").contains(name)) {
                            throw new IllegalArgumentException("Hidden hand view needs a rule and no preset");
                        }
                        hidden.computeIfAbsent(name, ignored -> new ArrayList<>()).add(rule);
                        continue;
                    }
                    val key = view.getString("preset", "");
                    val preset = presets.getCompound(key);
                    if (preset == null) throw new IllegalArgumentException("Missing preset");
                    val asset = world.resolve(key, preset);
                    val manager = Minecraft.getInstance().getResourceManager();
                    if (asset instanceof WorldSprite sprite ? !sprite.available(texture -> manager.getResource(texture).isPresent())
                        : !(asset instanceof BedrockModel model) || !model.available()) {
                        throw new IllegalArgumentException("Invalid asset");
                    }
                    val value = new ModelView(id, name, asset, preset, view);
                    views.put(value.id, value);
                    if (rule != null) byView.computeIfAbsent(name, ignored -> new ArrayList<>()).add(new Candidate(rule, value));
                } catch (IOException | RuntimeException error) {
                    rejected++;
                    java.util.logging.Logger.getLogger("NeigeEngine").warning("无法加载物品模型 " + id + "/" + name);
                }
            }
        }
    }

    public void refresh(@NonNull WorldEffects world, @NonNull NbtCompound presets) {
        load(world, presets, source, modern);
        for (val slots : costumes.values()) slots.values().removeIf(layer -> !views.containsKey(layer.view()));
        costumes.values().removeIf(Map::isEmpty);
    }

    public void tick(float time) {
        HeldMotion.tick();
        this.time = time;
        if (costumes.isEmpty() && !textures.dirty) return;
        val level = Minecraft.getInstance().level;
        if (costumes.keySet().removeIf(id -> level == null || !(pers.neige.engine.client.platform.ClientAccess.entity(level, id) instanceof LivingEntity target) || !target.isAlive()))
            textures.dirty = true;
        textures.tick(costumes.values(), views);
    }

    public boolean costume(@NonNull UUID target, @NonNull String slot, @NonNull String id) {
        val layer = CostumeCommand.parse(slot + " " + id);
        return layer != null && costume(target, layer);
    }

    public boolean costume(@NonNull UUID target, @NonNull CostumeCommand layer) {
        if (layer.model().equals("restore")) {
            val slots = costumes.get(target);
            if (slots != null) {
                if (slots.remove(layer.slot()) != null) textures.dirty = true;
                if (slots.isEmpty()) costumes.remove(target);
            }
            return true;
        }
        val level = Minecraft.getInstance().level;
        val view = layer.view();
        if (level == null || !(pers.neige.engine.client.platform.ClientAccess.entity(level, target) instanceof LivingEntity entity) || !entity.isAlive()
            || !views.containsKey(view) || !costumes.containsKey(target) && costumes.size() >= 128) return false;
        val slots = costumes.computeIfAbsent(target, ignored -> new LinkedHashMap<>());
        if (!CostumeLayer.put(slots, layer)) return false;
        textures.dirty = true;
        return true;
    }

    boolean hasViews() { return !views.isEmpty() || !hidden.isEmpty(); }
    private boolean hidden(ItemStack stack, String context) {
        var list = hidden.get(context);
        if (list == null || stack.isEmpty()) return false;
        ItemComponentView item = null;
        for (var rule : list) {
            if (rule.material != null && rule.material != stack.getItem()) continue;
            if (item == null) item = ClientItemCondition.view(stack);
            if (rule.matches(item)) return true;
        }
        return false;
    }

    void equipment(@NonNull LivingEntity entity, @NonNull HumanoidRenderState state) {
        if (views.isEmpty() || !LivingModel.visible(entity, state) || state.getRenderData(LivingFrame.MODEL) != null) return;
        val slots = costumes.get(entity.getUUID());
        List<EquipmentFrame.Piece> pieces = null;
        for (val slot : SLOTS) {
            val name = slot.getName();
            val layer = slots == null ? null : slots.get(name);
            val selected = layer == null ? null : views.get(layer.view());
            val view = selected == null ? lookup(entity.getItemBySlot(slot), name) : selected;
            if (view == null) continue;
            if (pieces == null) pieces = new ArrayList<>(4);
            pieces.add(selected == null ? view.plain : new EquipmentFrame.Piece(view, layer.bones(), textures.texture(layer)));
            EquipmentFrame.mask(state, slot);
        }
        if (slots != null) for (val layer : slots.values()) {
            if (!layer.custom()) continue;
            val view = views.get(layer.view());
            if (view == null) continue;
            if (pieces == null) pieces = new ArrayList<>(slots.size());
            pieces.add(new EquipmentFrame.Piece(view, layer.bones(), textures.texture(layer)));
        }
        if (pieces != null) state.setRenderData(EquipmentFrame.KEY, new EquipmentFrame(pieces, time));
    }

    @Nullable ModelView lookup(@NonNull ItemStack stack, @NonNull String context) {
        if (stack.isEmpty()) return null;
        val list = byView.get(context);
        if (list == null) return null;
        ItemComponentView item = null;
        for (val candidate : list) {
            val rule = candidate.rule;
            if (rule.material != null && rule.material != stack.getItem()) continue;
            if (item == null) item = ClientItemCondition.view(stack);
            if (rule.matches(item)) return candidate.view;
        }
        fallback++;
        return null;
    }

    public boolean replace(@NonNull ItemStackRenderState state, @NonNull ItemStack stack, @NonNull ItemDisplayContext display) {
        if (byView.isEmpty() && hidden.isEmpty()) return false;
        val context = switch (display) {
            case GUI -> "gui";
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> "first-person";
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> "third-person";
            case GROUND -> "ground";
            case FIXED -> "fixed";
            default -> "";
        };
        val side = switch (display) {
            case FIRST_PERSON_LEFT_HAND, THIRD_PERSON_LEFT_HAND -> "-left";
            case FIRST_PERSON_RIGHT_HAND, THIRD_PERSON_RIGHT_HAND -> "-right";
            default -> "";
        };
        if (!side.isEmpty() && (hidden(stack, context) || hidden(stack, context + side))) return true;
        var view = side.isEmpty() ? null : lookup(stack, context + side);
        if (view == null) view = lookup(stack, context);
        if (view == null) return false;
        val motion = context.equals("first-person") && !view.track.isEmpty()
            ? HeldMotion.sample(net.minecraft.client.Minecraft.getInstance().player, view) : null;
        if (motion == null) view.install(state, time);
        else motion.model().install(state, motion.seconds());
        return true;
    }

    public @NonNull JsonObject state() {
        val data = new JsonObject();
        val results = new JsonObject();
        views.forEach((key, value) -> results.add(key, value.state()));
        data.add("views", results);
        data.addProperty("costumes", costumes.size());
        data.addProperty("costume-textures", textures.size());
        data.addProperty("costume-pixels", textures.pixels());
        data.addProperty("rejected", rejected);
        data.addProperty("fallback", fallback);
        return data;
    }
}
