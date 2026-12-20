package pers.neige.engine.manager;

import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.neigeitems.action.ActionContext;
import pers.neige.neigeitems.action.node.NodeParser;
import pers.neige.neigeitems.manager.BaseActionManager;

/** Exposes post input/output maps to ordinary NeigeItems action text. */
@Getter
public final class PostMapParser extends NodeParser {
    private final @NonNull String id;

    public PostMapParser(@NonNull BaseActionManager manager, @NonNull String id) {
        super(manager);
        this.id = id;
    }

    @Override public @NonNull String getId() { return id; }

    @Override public @Nullable String parse(@NonNull ActionContext context, @NonNull String params) {
        val values = context.getParams();
        if (values == null) return null;
        Object value = values.get(id);
        for (String key : params.split("[./]")) {
            if (!(value instanceof Map<?, ?> map)) return null;
            value = map.get(key);
        }
        return value == null ? null : String.valueOf(value);
    }
}
