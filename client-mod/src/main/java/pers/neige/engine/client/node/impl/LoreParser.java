package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;

public final class LoreParser extends UnsupportedParser {
    public LoreParser(@NonNull NodeResolver resolver) { super(resolver, "lore"); }
}
