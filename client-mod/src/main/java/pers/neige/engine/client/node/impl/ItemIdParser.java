package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;

public final class ItemIdParser extends ComponentValueParser {
    public ItemIdParser(@NonNull NodeResolver resolver) { super(resolver, "item_id", "item"); }
}
