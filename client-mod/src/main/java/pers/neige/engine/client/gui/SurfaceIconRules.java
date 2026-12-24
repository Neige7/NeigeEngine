package pers.neige.engine.client.gui;

import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.gui.tooltip.ClientItemCondition;

/** Optional flat artwork on an item surface. Rules are data, never executable client scripts. */
public final class SurfaceIconRules {
    public enum Mode { EQUALS, SUFFIX, CONTAINS, NAME_OR_LORE }
    public record Rule(String material, Mode mode, String text, String except, boolean plain, String image,
                       double factor, double offsetX, double offsetY) {
        public Rule {
            Objects.requireNonNull(mode);
            if (material == null || !material.matches("[a-z0-9_.-]+:[a-z0-9/_.-]+") || text == null || text.isEmpty()
                    || text.length()>256 || except == null || except.length()>256 || image == null
                    || !image.matches("[a-z0-9_.-]+:[a-z0-9/_.-]+") || image.contains("..")
                    || !Double.isFinite(factor) || factor<=0 || factor>32
                    || !(Math.abs(offsetX)<=8192) || !(Math.abs(offsetY)<=8192))
                throw new IllegalArgumentException("invalid item icon rule");
        }
        boolean matches(String name,Supplier<List<String>> lore) {
            if (!except.isEmpty() && name.endsWith(except)) return false;
            return switch (mode) {
                case EQUALS -> name.equals(text);
                case SUFFIX -> name.endsWith(text);
                case CONTAINS -> name.contains(text);
                case NAME_OR_LORE -> name.contains(text) || lore.get().stream().anyMatch(line -> line.contains(text));
            };
        }
    }
    private final Map<String,List<Rule>> byMaterial;
    public SurfaceIconRules(Collection<Rule> definitions) {
        if (definitions.size()>16384) throw new IllegalArgumentException("too many icon definitions");
        Map<String,List<Rule>> index=new HashMap<>();
        for (Rule rule:definitions) index.computeIfAbsent(rule.material,ignored->new ArrayList<>()).add(rule);
        index.replaceAll((id,rows)->List.copyOf(rows));
        byMaterial=Map.copyOf(index);
    }
    /** Order in the catalog is significant. Resolve lore lazily and only on a matching material. */
    public @Nullable Rule resolve(String material,String plain,String colored,Supplier<List<String>> plainLore,
                                  Supplier<List<String>> coloredLore) {
        List<Rule> rules=byMaterial.get(material);
        if(rules==null)return null;
        for(Rule rule:rules)if(rule.matches(rule.plain?plain:colored,rule.plain?plainLore:coloredLore))return rule;
        return null;
    }
    public @Nullable Rule resolve(ItemStack stack) {
        if(stack.isEmpty())return null;
        String material=BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        if(!byMaterial.containsKey(material))return null;
        var v=ClientItemCondition.view(stack);
        return resolve(material,Objects.toString(v.name(true),""),Objects.toString(v.name(false),""),
                        ()->v.lore(true),()->v.lore(false));
    }
}
