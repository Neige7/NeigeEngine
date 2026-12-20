package pers.neige.engine.manager;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.ConfigurationSection;
import pers.neige.engine.common.entity.EntityCondition;
import pers.neige.engine.common.entity.EntityRule;

/** One immutable set of named conditions per reload, shared by health bars and entity models. */
public record EntityConditionCatalog(@NonNull Map<String, EntityCondition> named) {
    static final @NonNull EntityConditionCatalog EMPTY = new EntityConditionCatalog(Map.of());

    public EntityConditionCatalog {
        named = Map.copyOf(named);
    }

    public static @NonNull EntityConditionCatalog load(@NonNull ConfigurationSection definitions) throws IOException {
        val named = new LinkedHashMap<String, EntityCondition>();
        for (val id : definitions.getKeys(false)) {
            try {
                EntityCondition.validateId(id);
                val section = definitions.getConfigurationSection(id);
                if (section == null) throw new IllegalArgumentException("需要实体条件配置节");
                named.put(id, EntityCondition.compile(GuiManager.rawMap(section)));
            } catch (IllegalArgumentException error) {
                throw new IOException("entity-conditions/ 中 " + id + " 无效，" + error.getMessage(), error);
            }
        }
        return new EntityConditionCatalog(named);
    }

    public @NonNull EntityRule rule(@NonNull String source, @NonNull ConfigurationSection section) throws IOException {
        val inline = section.getConfigurationSection("entity-condition");
        if (section.contains("entity-condition") && inline == null || section.contains("rule") && !section.isString("rule")) {
            throw new IOException(source + " 的 entity-condition 应为配置节，rule 应为字符串");
        }
        try {
            return EntityRule.compile(inline == null ? null : EntityCondition.compile(GuiManager.rawMap(inline)),
                section.getString("rule"), named);
        } catch (IllegalArgumentException error) {
            throw new IOException(source + " 的实体规则无效，" + error.getMessage(), error);
        }
    }
}
