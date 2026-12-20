package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;

public final class NameParser extends UnsupportedParser {
    public NameParser(@NonNull NodeResolver resolver) { super(resolver, "name"); }
}
